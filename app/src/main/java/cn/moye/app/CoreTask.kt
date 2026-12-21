package cn.moye.app

enum class CoreTask(
    val label: String,
    val roleIndex: Int,
    val jsonMode: Boolean,
    val reasoning: ReasoningLevel,
    val temperature: Double,
    val outputLimit: Int
) {
    BOOTSTRAP("开书设定", 0, true, ReasoningLevel.HIGH, 0.8, 8000),
    OUTLINE("总纲", 0, false, ReasoningLevel.HIGH, 0.7, 8000),
    OUTLINE_CRITIC("总纲审阅", 0, false, ReasoningLevel.MEDIUM, 0.3, 4000),
    CHARACTER("人物补全", 0, true, ReasoningLevel.MEDIUM, 0.8, 3000),
    ROLL_CHAPTERS("滚动3章细纲", 1, true, ReasoningLevel.HIGH, 0.7, 6000),
    SCENE_PLAN("场景卡构思", 1, true, ReasoningLevel.HIGH, 0.7, 8000),
    PLAN_CHECK("构思自检", 1, true, ReasoningLevel.MEDIUM, 0.2, 6000),
    DIRECTOR_CARDS("导演剧情卡", 1, true, ReasoningLevel.MEDIUM, 0.9, 3000),
    SCENE_WRITE("场景执笔", 3, false, ReasoningLevel.LOW, 0.95, 6000),
    SEGMENT_WRITE("续写一段", 3, false, ReasoningLevel.LOW, 0.95, 3000),
    POLISH("局部润色", 3, false, ReasoningLevel.LOW, 0.8, 3000),
    REVISE("AI腔局部改写", 3, true, ReasoningLevel.LOW, 0.8, 3000),
    CRITIC_FIX("硬伤修补", 3, true, ReasoningLevel.LOW, 0.5, 3000),
    TITLES("章名", 3, true, ReasoningLevel.LOW, 0.9, 1000),
    CRITIC("逻辑审稿", 4, true, ReasoningLevel.MEDIUM, 0.2, 4000),
    EXTRACT("账本入账", 2, true, ReasoningLevel.LOW, 0.2, 4000),
    SUMMARY("章摘要", 2, false, ReasoningLevel.LOW, 0.3, 1500),
    ARC_SUMMARY("阶段摘要", 2, false, ReasoningLevel.LOW, 0.3, 2000),
    STYLE("文风画像", 2, true, ReasoningLevel.LOW, 0.2, 2000),
    REPAIR("JSON修复", 2, true, ReasoningLevel.NONE, 0.0, 4000),
    DISCUSS("商量室", 1, false, ReasoningLevel.LOW, 0.8, 4000),
    DISCUSS_EXTRACT("商量整理", 1, true, ReasoningLevel.LOW, 0.2, 4000)
}
