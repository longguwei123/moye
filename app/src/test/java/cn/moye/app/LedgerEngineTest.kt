package cn.moye.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LedgerEngineTest {

    @Test
    fun foldEventSourcingSupportsHistoryReplayAndBranchIsolation() {
        val entities = listOf(
            LedgerEntity("b1", "character:林凡", LedgerEntityType.CHARACTER, "林凡", aliases = listOf("小凡")),
            LedgerEntity("b1", "character:苏瑶", LedgerEntityType.CHARACTER, "苏瑶"),
            LedgerEntity("b1", "character:王长老", LedgerEntityType.CHARACTER, "王长老"),
            LedgerEntity("b1", "item:血玉佩", LedgerEntityType.ITEM, "血玉佩"),
            LedgerEntity("b1", "secret:林凡身世", LedgerEntityType.SECRET, "林凡身世", attrs = mapOf("keywords" to "身世,遗孤"))
        )
        val changes = listOf(
            LedgerChange(1, "b1", "main", 1, 0, LedgerChangeOp.SET, "character:林凡", "level", "", "练气三层"),
            LedgerChange(2, "b1", "main", 2, 0, LedgerChangeOp.GIVE, "item:血玉佩", "", "老者", "林凡"),
            LedgerChange(3, "b1", "main", 3, 0, LedgerChangeOp.SET, "character:林凡", "level", "练气三层", "练气四层"),
            LedgerChange(4, "b1", "main", 3, 1, LedgerChangeOp.MOVE, "character:林凡", "", "", "青云宗后山"),
            LedgerChange(5, "b1", "main", 4, 0, LedgerChangeOp.LEARN, "secret:林凡身世", "", "", "", "character:苏瑶"),
            LedgerChange(6, "b1", "main", 4, 1, LedgerChangeOp.STATUS, "character:王长老", "", "在世", "死亡"),
            LedgerChange(7, "b1", "main", 4, 2, LedgerChangeOp.OPEN, "thread:三年之约", "", "", "宗门大比", dueChapter = 30),
            LedgerChange(8, "b1", "main", 5, 0, LedgerChangeOp.RELATE, "character:林凡", "", "", "结盟", "character:苏瑶"),
            // Alt branch should not affect main branch
            LedgerChange(9, "b1", "alt", 3, 0, LedgerChangeOp.SET, "character:林凡", "level", "练气三层", "金丹期")
        )

        val snapCh2 = LedgerFolder.fold("b1", "main", entities, changes, emptyList(), upToChapter = 2)
        val linCh2 = snapCh2.characters.first { it.name == "林凡" }
        assertEquals("练气三层", linCh2.levels["level"])
        assertTrue(linCh2.items.contains("血玉佩"))
        assertFalse(snapCh2.characters.first { it.name == "王长老" }.isDead)

        val snapCh5 = LedgerFolder.fold("b1", "main", entities, changes, emptyList(), upToChapter = 5)
        val linCh5 = snapCh5.characters.first { it.name == "林凡" }
        assertEquals("练气四层", linCh5.levels["level"])
        assertEquals("青云宗后山", linCh5.location)
        assertEquals("结盟", linCh5.relations["苏瑶"])
        assertTrue(snapCh5.characters.first { it.name == "王长老" }.isDead)
        assertTrue(snapCh5.characters.first { it.name == "苏瑶" }.knownSecrets.contains("林凡身世"))
        assertEquals(1, snapCh5.threads.count { it.isOpen && it.name == "三年之约" })

        val snapAlt = LedgerFolder.fold("b1", "alt", entities, changes, emptyList(), upToChapter = 5)
        assertEquals("金丹期", snapAlt.characters.first { it.name == "林凡" }.levels["level"])
    }

    @Test
    fun rulesDetectDeadCharacterButExcludeFlashbackContext() {
        val entities = listOf(
            LedgerEntity("b1", "character:王长老", LedgerEntityType.CHARACTER, "王长老", attrs = mapOf("status" to "死亡"))
        )
        val snap = LedgerFolder.fold("b1", "main", entities, emptyList(), emptyList())

        val positive = LedgerRules.auditChapter(
            chapterIndex = 10,
            chapterText = "大殿门开了，王长老冷笑一声走了进来，抬手拍向桌面。",
            snapshotBeforeChapter = snap
        )
        assertTrue(positive.any { it.ruleId == "dead_character_appears" && it.severity == LedgerIssueSeverity.SUSPECT })

        val flashback = LedgerRules.auditChapter(
            chapterIndex = 10,
            chapterText = "林凡站在后山，突然回忆起王长老生前留下的最后一句遗言。",
            snapshotBeforeChapter = snap
        )
        assertFalse(flashback.any { it.ruleId == "dead_character_appears" })
    }

    @Test
    fun rulesDetectLevelRegressionAndJumpAcrossMultipleLadders() {
        val ladders = listOf(
            LedgerLadder("b1", "cultivation", "修为", listOf("练气一层", "练气二层", "练气三层", "练气四层", "筑基一层")),
            LedgerLadder("b1", "alchemy", "炼丹", listOf("一品", "二品", "三品", "四品"))
        )
        val entities = listOf(
            LedgerEntity("b1", "character:林凡", LedgerEntityType.CHARACTER, "林凡", attrs = mapOf("level" to "练气三层"))
        )
        val snap = LedgerFolder.fold("b1", "main", entities, emptyList(), ladders)

        val regChange = LedgerChange(0, "b1", "main", 8, 0, LedgerChangeOp.SET, "character:林凡", "level", "练气三层", "练气二层")
        val regIssues = LedgerRules.auditChapter(8, "林凡运转灵力。", snap, pendingChanges = listOf(regChange))
        assertTrue(regIssues.any { it.ruleId == "level_regression" && it.severity == LedgerIssueSeverity.HARD })

        val jumpChange = LedgerChange(0, "b1", "main", 8, 0, LedgerChangeOp.SET, "character:林凡", "炼丹", "一品", "四品")
        val jumpIssues = LedgerRules.auditChapter(8, "丹炉炸响。", snap, pendingChanges = listOf(jumpChange), maxLevelJump = 2)
        assertTrue(jumpIssues.any { it.ruleId == "level_jump" && it.severity == LedgerIssueSeverity.REMINDER })
    }

    @Test
    fun rulesDetectItemHolderMismatchSecretLeakAndDueThread() {
        val entities = listOf(
            LedgerEntity("b1", "character:林凡", LedgerEntityType.CHARACTER, "林凡"),
            LedgerEntity("b1", "character:赵虎", LedgerEntityType.CHARACTER, "赵虎"),
            LedgerEntity("b1", "item:血玉佩", LedgerEntityType.ITEM, "血玉佩", attrs = mapOf("holder" to "林凡")),
            LedgerEntity(
                "b1", "secret:黑铁残卷真相", LedgerEntityType.SECRET, "黑铁残卷真相",
                attrs = mapOf("keywords" to "残卷真相,上古密藏", "knowers" to "林凡")
            ),
            LedgerEntity(
                "b1", "thread:三年之约", LedgerEntityType.THREAD, "三年之约",
                attrs = mapOf("dueChapter" to "12", "status" to "未回收"),
                createdChapter = 2
            )
        )
        val snap = LedgerFolder.fold("b1", "main", entities, emptyList(), emptyList())

        val text = """
            赵虎冷哼一声，反手拿出那块血玉佩晃了晃。
            赵虎压低声音道：“别装了，上古密藏的下落我早就一清二楚！”
        """.trimIndent()

        val issues = LedgerRules.auditChapter(12, text, snap)
        assertTrue(issues.any { it.ruleId == "item_holder_mismatch" })
        assertTrue(issues.any { it.ruleId == "secret_knowledge_leak" })
        assertTrue(issues.any { it.ruleId == "thread_due" })
    }

    @Test
    fun legacyImporterReadsKnowledgeAndStoryStateWithoutMutatingSource() {
        val bookJson = JSONObject()
            .put(
                "knowledge",
                JSONObject().put(
                    "entries",
                    JSONArray().put(
                        JSONObject()
                            .put("kind", "character")
                            .put("name", "林凡")
                            .put("aliases", "小凡，林师弟")
                            .put("faction", "青云宗")
                            .put("powerTier", "练气三层")
                    )
                )
            )
            .put(
                "storyState",
                JSONObject().put(
                    "facts",
                    JSONArray().put(
                        JSONObject()
                            .put("kind", "foreshadow")
                            .put("name", "旧表刻字")
                            .put("details", "表盖内侧刻着乳名")
                            .put("status", "未回收")
                            .put("sourceChapter", 1)
                    )
                )
            )
        val before = bookJson.toString()
        val imported = LedgerLegacyImporter.extractFromBookJson("book-1", bookJson)
        assertEquals(before, bookJson.toString())
        assertEquals(2, imported.size)
        assertTrue(imported.any { it.type == LedgerEntityType.CHARACTER && it.name == "林凡" && "小凡" in it.aliases })
        assertTrue(imported.any { it.type == LedgerEntityType.THREAD && it.name == "旧表刻字" })
    }

    @Test
    fun compactFormatterAndProposalParserWorkEndToEnd() {
        val json = JSONObject(
            """
            {
              "changes": [
                {"op": "set", "entity": "character:林凡", "field": "level", "from": "练气三层", "to": "练气四层", "evidence": "灵气贯通四脉"},
                {"op": "open", "entity": "thread:秘境钥匙", "to": "需在百章前集齐三把", "dueChapter": 90, "evidence": "还差两枚残片"}
              ],
              "newEntities": [
                {"type": "item", "name": "青铜残片", "detail": "刻有古篆"}
              ]
            }
            """.trimIndent()
        )
        val proposal = LedgerExtractAdapter.parseProposal("b1", "main", 5, "第5章", json, null, emptyList())
        assertEquals(2, proposal.changes.size)
        assertEquals(1, proposal.newEntities.size)

        val snap = LedgerFolder.fold("b1", "main", emptyList(), proposal.changes.map { it.change }, emptyList())
        val compact = LedgerSnapshotFormatter.formatCompact(snap, setOf("林凡"), currentChapter = 85)
        assertTrue(compact.contains("林凡｜练气四层"))
        assertTrue(compact.contains("待回收：秘境钥匙（第90章到期）"))
    }

    @Test
    fun legacyImporterSupportsAuthenticKnowledgeArraysDynamicStatusAndStoryState() {
        val bookJson = JSONObject()
            .put(
                "knowledge",
                JSONObject().put(
                    "entries",
                    JSONArray().put(
                        JSONObject()
                            .put("kind", "character")
                            .put("name", "韩立")
                            .put("aliases", JSONArray().put("韩师兄").put("厉飞雨"))
                            .put("dynamicStatus", "dead")
                            .put("powerTier", "元婴中期")
                    )
                )
            )
            .put(
                "storyState",
                JSONObject()
                    .put(
                        "threads",
                        JSONArray().put(
                            JSONObject()
                                .put("name", "虚天鼎之约")
                                .put("details", "三百年后开启")
                                .put("status", "open")
                                .put("sourceChapterIndex", 2)
                        )
                    )
                    .put(
                        "entities",
                        JSONArray().put(
                            JSONObject()
                                .put("kind", "item")
                                .put("name", "掌天瓶")
                                .put("details", "催熟灵药")
                                .put("sourceChapterIndex", 0)
                        )
                    )
            )

        val imported = LedgerLegacyImporter.extractFromBookJson("book-auth", bookJson)
        val charEntity = imported.first { it.type == LedgerEntityType.CHARACTER && it.name == "韩立" }
        assertEquals(listOf("韩师兄", "厉飞雨"), charEntity.aliases)
        assertEquals("死亡", charEntity.attrs["status"])

        val threadEntity = imported.first { it.type == LedgerEntityType.THREAD && it.name == "虚天鼎之约" }
        assertEquals(3, threadEntity.createdChapter)
        assertEquals("未回收", threadEntity.attrs["status"])

        val itemEntity = imported.first { it.type == LedgerEntityType.ITEM && it.name == "掌天瓶" }
        assertEquals(1, itemEntity.createdChapter)
    }

    @Test
    fun secretLeakPicksNearestSpeakerBeforeQuoteAndBackupOuterEnvelopeStaysValid() {
        val entities = listOf(
            LedgerEntity("b1", "character:林凡", LedgerEntityType.CHARACTER, "林凡"),
            LedgerEntity("b1", "character:赵虎", LedgerEntityType.CHARACTER, "赵虎"),
            LedgerEntity(
                "b1", "secret:黑铁残卷真相", LedgerEntityType.SECRET, "黑铁残卷真相",
                attrs = mapOf("keywords" to "上古密藏", "knowers" to "林凡")
            )
        )
        val snap = LedgerFolder.fold("b1", "main", entities, emptyList(), emptyList())

        // Unknowing listener 赵虎 appears first, knowing speaker 林凡 speaks immediately before quote -> no leak!
        val safeLine = "赵虎一愣，听见林凡低声道：“上古密藏的下落只有我知道。”"
        val issues = LedgerRules.auditChapter(5, safeLine, snap)
        assertFalse(issues.any { it.ruleId == "secret_knowledge_leak" })

        // Verify BackupPolicy.encode + outer ledgerBackup/ledgerSha256 preserves inner payload validation
        val minimalBook = JSONObject()
            .put("id", "b1")
            .put("title", "测试书")
            .put("chapters", JSONArray())
        val minimalRoot = JSONObject()
            .put("schema", 1)
            .put("books", JSONArray().put(minimalBook))
        val baseEncoded = BackupPolicy.encode(minimalRoot, 1700000000000L)
        val ledgerPayload = JSONObject().put("schema", 1).put("dbVersion", 3).toString()
        val withLedger = JSONObject(baseEncoded)
            .put("ledgerBackup", ledgerPayload)
            .put("ledgerSha256", BackupPolicy.sha256(ledgerPayload.toByteArray(Charsets.UTF_8)))
            .toString()

        val decoded = BackupPolicy.decode(withLedger)
        assertEquals(1, decoded.getJSONArray("books").length())
        assertEquals("测试书", decoded.getJSONArray("books").getJSONObject(0).getString("title"))
    }
}
