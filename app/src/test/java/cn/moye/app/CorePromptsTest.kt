package cn.moye.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CorePromptsTest {

    private fun locateAssetFile(): File {
        val candidates = listOf(
            File("src/main/assets/prompts/core_v3.json"),
            File("app/src/main/assets/prompts/core_v3.json")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Cannot find core_v3.json from ${File(".").absolutePath}")
    }

    @Test
    fun allAppendixATemplatesExistAndRenderCleanly() {
        val prompts = CorePrompts.loadFromFile(locateAssetFile())
        val expectedIds = listOf(
            "book.bootstrap", "chapter.roll", "chapter.plan", "plan.check",
            "scene.write", "segment.write", "prose.revise", "selection.polish",
            "chapter.critic", "critic.fix", "chapter.titles", "director.cards",
            "outline.architect", "outline.critic", "character.fill", "discuss",
            "state.extract", "arc.summary", "style.profile", "json.repair"
        )
        for (id in expectedIds) {
            assertTrue("Missing template $id", prompts.hasTemplate(id))
            val keys = prompts.placeholders(id)
            val values = keys.associateWith { "" } // test fallback rendering too
            val (sys, usr) = prompts.render(id, values)
            assertFalse("Unreplaced placeholder in system of $id", sys.contains("{{"))
            assertFalse("Unreplaced placeholder in user of $id", usr.contains("{{"))
        }
    }

    @Test
    fun jsonTemplatesMentionJson() {
        val prompts = CorePrompts.loadFromFile(locateAssetFile())
        val jsonTemplates = listOf(
            "chapter.roll", "chapter.plan", "plan.check", "prose.revise",
            "chapter.critic", "critic.fix", "chapter.titles", "director.cards",
            "state.extract", "style.profile", "json.repair"
        )
        for (id in jsonTemplates) {
            val tpl = prompts.get(id)
            val combined = tpl.system + "\n" + tpl.user
            assertTrue("JSON template $id must mention JSON", combined.contains("JSON"))
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun missingPlaceholderThrows() {
        val prompts = CorePrompts.loadFromFile(locateAssetFile())
        prompts.render("scene.write", emptyMap())
    }
}
