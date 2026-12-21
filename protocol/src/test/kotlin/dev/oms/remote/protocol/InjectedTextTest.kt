package dev.oms.remote.protocol

import dev.oms.remote.protocol.api.TranscriptItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InjectedTextTest {
    @Test
    fun splitTakesHarnessBlocksOutOfWhatTheUserTyped() {
        val split = InjectedText.split(
            "Fix the <b>login</b> page\n\n<system-reminder>\nToday: 2026-12-21; cwd: '/home/u'.\n</system-reminder>\n" +
                "<system-notice id=\"skills\">\nSkills changed.\n</system-notice>",
        )
        assertEquals("Fix the <b>login</b> page", split.text)
        assertEquals(listOf("system-reminder", "system-notice"), split.blocks.map { it.tag })
        assertEquals("Today: 2026-12-21; cwd: '/home/u'.", split.blocks[0].body)
        assertEquals(mapOf("id" to "skills"), split.blocks[1].attrs)
    }

    @Test
    fun splitKeepsUnclosedTagsAndOtherTagsAsText() {
        val typed = "Why does <system-notice> show up?\nAlso <div>x</div> and <task-result>y</task-result>"
        val split = InjectedText.split(typed)
        assertEquals(typed, split.text)
        assertTrue(split.blocks.isEmpty())
    }

    @Test
    fun splitTakesTheLeadLineOfAParentMessage() {
        val split = InjectedText.split("[Wait interrupted by message]\n<irc from=\"parent\" agent=\"Main\">\nStop and report.\n</irc>")
        assertEquals("", split.text)
        val block = split.blocks.single()
        assertEquals("[Wait interrupted by message]", block.lead)
        assertEquals("Stop and report.", block.body)
        assertEquals("Message from Main", InjectedText.blockLabel(block))
    }

    @Test
    fun splitHandlesNestedBlocksOfTheSameTag() {
        val split = InjectedText.split("<system-notice>outer <system-notice>inner</system-notice> end</system-notice>after")
        assertEquals("after", split.text)
        assertEquals("outer <system-notice>inner</system-notice> end", split.blocks.single().body)
    }

    @Test
    fun unwrapRemovesOneEnvelopeAroundEverything() {
        assertEquals("Background job bg_1 has completed.", InjectedText.unwrap("<system-notice>\nBackground job bg_1 has completed.\n</system-notice>\n"))
        assertEquals("body", InjectedText.unwrap("<irc>body</irc>"))
        assertEquals("text <system-notice>x</system-notice>", InjectedText.unwrap("text <system-notice>x</system-notice>"))
    }

    @Test
    fun summaryIsTheFirstLineWorthReading() {
        assertEquals("Bounty Report Workflow", InjectedText.summary("\n<task-result id=\"1\">\n```md\n# **Bounty** Report `Workflow`\nmore"))
        assertEquals("first item", InjectedText.summary("---\n- first item\n- second"))
        assertNull(InjectedText.summary("\n  \n<meta/>\n"))
        assertEquals(200, InjectedText.summary("x".repeat(500))?.length)
    }

    @Test
    fun asyncResultNoticeUsesItsJobDetails() {
        val content = "<system-notice>\nBackground job bg_1 (pwd) has completed.\nResume your work using the result below.\n/tmp/x\n</system-notice>"
        val details = Fixtures.json("""{"jobs":[{"jobId":"bg_1","type":"bash","status":"failed","label":"pwd; ls","durationMs":65000}]}""")
        assertEquals(
            TranscriptItem.Custom(
                key = "k",
                customType = "async-result",
                text = "Background job bg_1 (pwd) has completed.\nResume your work using the result below.\n/tmp/x",
                label = "Background job failed",
                summary = "pwd; ls · 1m 5s",
            ),
            InjectedText.customNotice("k", "async-result", content, details),
        )
        val many = Fixtures.json("""{"jobs":[{"jobId":"a","label":"explore"},{"jobId":"b","status":"failed"}]}""")
        val notice = InjectedText.customNotice("k", "async-result", content, many)
        assertEquals("2 background jobs finished · 1 failed", notice.label)
        assertEquals("explore, b", notice.summary)
    }

    @Test
    fun asyncResultWithoutDetailsFallsBackToItsText() {
        val notice = InjectedText.customNotice("k", "async-result", "<system-notice>\nBackground job bg_1 has completed.\n</system-notice>", null)
        assertEquals("Background job", notice.label)
        assertEquals("Background job bg_1 has completed.", notice.summary)
    }

    @Test
    fun ircNoticeShowsTheMessageWithoutReplyInstructions() {
        val content = "<irc>\nIncoming IRC message from agent `Halibut`:\n\nBlocker: HEAD moved\nDetails follow\n\nIf response expected, reply via `write`.\n</irc>"
        val details = Fixtures.json("""{"from":"Halibut","id":"m1","message":"Blocker: HEAD moved\nDetails follow"}""")
        assertEquals(
            TranscriptItem.Custom("k", "irc:incoming", "Blocker: HEAD moved\nDetails follow", label = "Message from Halibut", summary = "Blocker: HEAD moved"),
            InjectedText.customNotice("k", "irc:incoming", content, details),
        )
    }

    @Test
    fun launchCompletionAndUnknownTypes() {
        val daemon = Fixtures.json("""{"daemons":[{"name":"srv","state":"exited","exitCode":1,"startedAt":1000,"exitedAt":4000}]}""")
        val launch = InjectedText.customNotice("k", "launch-completion", "Supervised process srv exited (1)", daemon)
        assertEquals("Supervised process failed", launch.label)
        assertEquals("srv · exit 1 · 3s", launch.summary)

        val other = InjectedText.customNotice("k", "goal-budget-limit", "<system-notice>\n## Budget\nThe goal used its budget.\n</system-notice>", null)
        assertEquals("Goal budget limit", other.label)
        assertEquals("Budget", other.summary)
        assertEquals("## Budget\nThe goal used its budget.", other.text)
    }

    @Test
    fun skillPromptsKeepTheDraftTheUserTyped() {
        val details = Fixtures.json("""{"name":"bounty-report","path":"/s/SKILL.md","args":"draft it","lineCount":40}""")
        assertEquals("/skill:bounty-report draft it", InjectedText.skillDraft(details))
        assertEquals("/skill:x go", InjectedText.skillDraft(Fixtures.json("""{"name":"y","prompt":"/skill:x go"}""")))
        assertNull(InjectedText.skillDraft(null))
        val notice = InjectedText.customNotice("k", "skill-prompt", "[IMPORTANT: User invoked the \"bounty-report\" skill]\n\n# Workflow", details)
        assertEquals("Skill", notice.label)
        assertEquals("bounty-report", notice.summary)
    }

    @Test
    fun labelsReadLikeWords() {
        assertEquals("System reminder", InjectedText.humanize("system-reminder"))
        assertEquals("Irc relay", InjectedText.humanize("irc:relay"))
        assertEquals("Note", InjectedText.humanize("--"))
    }
}
