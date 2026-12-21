package cn.moye.app

import androidx.compose.runtime.Immutable

@Immutable
data class SkeletonFieldSpec(
    val key: String,
    val title: String,
    val maxChars: Int,
    val placeholder: String,
    val masterTip: String
)

@Immutable
data class OutlineTemplate(
    val id: String,
    val name: String,
    val tagline: String,
    val body: String
)

@Immutable
data class MasterCraftCard(
    val tag: String,
    val title: String,
    val formula: String,
    val example: String
)

/**
 * Public facade exposing safe read-only constants, craft guides & formatting utilities from
 * package-private Java domain classes to UI subpackages (cn.moye.app.ui.*).
 */
object MoyeDomainBridge {
    fun samplePackJson(): String = StoryPack.sample()

    const val SKELETON_TOTAL_LIMIT: Int = 420

    val skeletonSpecs: List<SkeletonFieldSpec> = listOf(
        SkeletonFieldSpec(
            key = GuidedStory.KEYS[0],
            title = "1. 核心卖点（一句话钩住读者）",
            maxChars = GuidedStory.LIMITS[0],
            placeholder = "例：夜班法医能听见遗物最后三句话，却在解剖台认出失踪十年的旧表。",
            masterTip = "心法：反差身份 + 独特能力/困境 + 立刻能想象出的画面。"
        ),
        SkeletonFieldSpec(
            key = GuidedStory.KEYS[1],
            title = "2. 主角执念与性格底色",
            maxChars = GuidedStory.LIMITS[1],
            placeholder = "例：怕死爱财的底层小法医，表面圆滑敷衍，实则绝不肯让冤死的人糊涂下葬。",
            masterTip = "心法：给主角一个「最想要的东西」和一个「明显缺点」，人立刻立起来。"
        ),
        SkeletonFieldSpec(
            key = GuidedStory.KEYS[2],
            title = "3. 核心压迫源与最大阻碍",
            maxChars = GuidedStory.LIMITS[2],
            placeholder = "例：每次听见遗言都会折损自己一段记忆，且幕后凶手就在市局高层里。",
            masterTip = "心法：没有代价的金手指不紧张；压迫源越近、越合法，张力越强。"
        ),
        SkeletonFieldSpec(
            key = GuidedStory.KEYS[3],
            title = "4. 开篇切入场景",
            maxChars = GuidedStory.LIMITS[3],
            placeholder = "例：暴雨停电夜，一具无名女尸送进停尸间，表盖内侧刻着主角的乳名。",
            masterTip = "心法：绝不从设定科普开头，直接扔进一个「已经出事」的具体夜晚。"
        ),
        SkeletonFieldSpec(
            key = GuidedStory.KEYS[4],
            title = "5. 黄金三章推进路线",
            maxChars = GuidedStory.LIMITS[4],
            placeholder = "例：第1章发现旧表触发遗言；第2章靠遗言当众推翻自杀定论遭排挤；第3章顺藤找到第一件证物，却引来真凶灭口警告。",
            masterTip = "心法：第1章抛困境，第2章亮底牌小破局，第3章给小爽点并挂上更大的钩子。"
        ),
        SkeletonFieldSpec(
            key = GuidedStory.KEYS[5],
            title = "6. 铁律底线与终局方向",
            maxChars = GuidedStory.LIMITS[5],
            placeholder = "例：不圣母不降智，绝不靠机械降神破案；终局揭开十年前旧案并守住最后一份记忆。",
            masterTip = "心法：提前立好「绝对不写什么」，比写什么更能防止中后期崩盘。"
        )
    )

    val outlineTemplates: List<OutlineTemplate> = listOf(
        OutlineTemplate(
            id = "upgrade_map",
            name = "升级换地图流",
            tagline = "玄幻 / 都市异能 / 职场逆袭",
            body = """【核心主线与终极目标】
主角从底层起步，围绕核心矛盾层层破局。

【第一卷：新手村立身（约 1–30 章）】
- 开局困境：
- 金手指/破局手段首次显威：
- 本卷小反派与压迫事件：
- 卷末大高潮与离开新手村的契机：

【第二卷：中层博弈与换地图（约 31–80 章）】
- 新舞台与新规则：
- 核心盟友与势均力敌的对手：
- 中期真相揭露（颠覆第一卷认知）：

【第三卷：终局铺垫与总清算】
- 前期核心伏笔集中回收：
- 最终对决与代价兑现："""
        ),
        OutlineTemplate(
            id = "suspense_onion",
            name = "悬疑剥洋葱双线流",
            tagline = "刑侦 / 诡异怪谈 / 都市悬疑",
            body = """【表线（单元案 / 眼前危机）】
- 案件一（引子，抛出核心异常）：
- 案件二（扩大范围，牵出关联人物）：
- 案件三（危机逼近主角身边）：

【里线（贯穿全书的终极谜底）】
- 表面凶手 / 误导红鲱鱼：
- 中期反转（原本信任的人出现破绽）：
- 真正幕后黑手与底层动机：

【核心伏笔清单（埋设 → 回收）】
1. 
2. 
3. """
        ),
        OutlineTemplate(
            id = "dual_strong_romance",
            name = "双强情感拉扯流",
            tagline = "言情 / 古言权谋 / 宿敌变搭档",
            body = """【双主角立场与初始错位】
- 主角 A 诉求与防线：
- 主角 B 诉求与隐瞒：
- 两人被迫绑定的契机：

【感情与事业四阶段】
- 第一阶段（互相试探 / 交锋占上风）：
- 第二阶段（并肩破局 / 动心却不肯先低头）：
- 第三阶段（立场冲突 / 信任危机与撕裂）：
- 第四阶段（底牌摊开 / 双向奔赴与共同清算）："""
        ),
        OutlineTemplate(
            id = "four_act_classic",
            name = "经典起承转合流",
            tagline = "中短篇 / 精品现实 / 历史权谋",
            body = """【起 · 打破日常】
- 原本的平衡生活与暗藏裂缝：
- 不可逆转的触发事件：

【承 · 步步加压】
- 主角尝试按旧办法解决，反而惹出更大麻烦：
- 关键盟友登场与第一次小胜：

【转 · 跌入低谷与认知颠覆】
- 原本的底牌失效 / 遭遇背叛或重创：
- 逼出主角真正蜕变的转折点：

【合 · 破釜沉舟与余韵】
- 最终决战（用前文埋下的细节破局）：
- 结局落点与人物变化："""
        )
    )

    val masterCraftCards: List<MasterCraftCard> = listOf(
        MasterCraftCard(
            tag = "开篇必杀",
            title = "黄金三章公式（不劝退读者）",
            formula = "第1章：直接丢进困境 + 亮出主角鲜明性格；第2章：反派/现实施压 + 主角靠小聪明或底牌反制；第3章：拿到第一个实在回报 + 抛出更大的悬念钩子。",
            example = "反例：花两千字介绍大陆历史和修炼等级。正例：一睁眼欠条拍在桌上，主角摸出半块旧铜钱反手把债主将了一军。"
        ),
        MasterCraftCard(
            tag = "去AI腔",
            title = "「展示动作」替代「命名情绪」",
            formula = "删掉“他非常愤怒/她心里五味杂陈/他不禁感到一丝恐惧”，改成手上的动作、呼吸停顿、视线躲闪或说错的一个词。",
            example = "把「他气得浑身发抖」改成「他把茶杯放回桌面，杯底磕出脆响，半晌只吐出一个“好”字。」"
        ),
        MasterCraftCard(
            tag = "对话质感",
            title = "潜台词交锋（别把话全说透）",
            formula = "好对白不是一问一答说明书，而是“各怀鬼胎”：允许打断、答非所问、借题发挥、沉默半拍。",
            example = "问：“昨晚你在哪？” 劣答：“我在家睡觉。” 优答：“你问这个，是觉得楼下那辆黑车跟我有关？”"
        ),
        MasterCraftCard(
            tag = "追读留存",
            title = "章末断章钩子四件套",
            formula = "不要在章末总结人生道理！在「刚推开门看见意外之人」「话说到最关键处被打断」「刚赢一局却收到坏消息」「发现旧物隐藏破绽」的瞬间直接停笔。",
            example = "刚把仇家送进大牢，主角转身擦汗，手机忽然震了一下——发信人正是三年前已经下葬的师父。"
        ),
        MasterCraftCard(
            tag = "手机节奏",
            title = "短段呼吸感与长短句交错",
            formula = "手机屏幕窄，单段尽量不超过 120–150 字；每 5～7 句穿插一句 4～8 字短句（如“门开了。”“不对。”），读起来瞬间有电影剪辑感。",
            example = "雨水砸在铁皮檐上噼啪作响，他握紧门把缓缓拧开半寸。屋里黑透了。只有桌角一点烟头火光，亮了半秒。"
        )
    )

    // Zero-latency offline Idea Slot Machine reels for beginners with zero inspiration
    val slotSettings: List<String> = listOf(
        "现代都市夜班世界", "民国旧租界雨夜", "宗门内卷修仙界", "末世废土避难所",
        "赛博霓虹底层街区", "大明/架空朝堂锦衣卫", "规则怪谈老旧小区", "近未来星际边陲矿站"
    )
    val slotProtagonists: List<String> = listOf(
        "极度怕死却爱财的底层法医", "被退婚后只想躺平收租的落魄世子", "嘴毒心软的二手旧货铺掌柜",
        "装疯卖傻保命的冷宫小太监", "重度社恐却战力爆表的夜班保安", "靠忽悠维生的三流民俗学者",
        "被踢出核心团队的背锅程序员", "脾气暴躁的退休老牌杀手"
    )
    val slotHooks: List<String> = listOf(
        "能听见旧物主人死前最后三句话", "每天零点能提前看到明天一条热搜/告示",
        "只要按规矩立下字据，违约者必遭反噬", "能看见每个人头顶最想隐瞒的一句谎言",
        "捡到一本会自己改写结局的破旧账本", "每次帮别人背黑锅都能反向偷走对方一项本事",
        "拥有一间只在午夜营业、只收秘密不收钱的当铺", "脑子里住着一位毒舌但见多识广的前朝老鬼"
    )
    val slotIncidents: List<String> = listOf(
        "今晚送来的无名尸身上，戴着自己十年前丢失的贴身信物",
        "刚想低调跑路，全城通缉令上的画像居然和自己一模一样",
        "死对头突然浑身是血敲开房门，把最要命的底牌塞进了自己怀里",
        "收到一封三年前已故亲人寄来的挂号信，里面只有一张今晚的车票",
        "原本走过场的考核突然变成真死人的局，唯一生路藏在一条没人看的老规矩里",
        "帮人修补一件古物时，夹层掉出一份写着自己名字的死亡名单"
    )

    val writingStyles: List<Pair<String, String>> = WritingStyle.IDS.indices.map { i ->
        WritingStyle.IDS[i] to WritingStyle.NAMES[i]
    }

    val languageScales: List<Pair<String, String>> = listOf(
        "clean" to "干净克制",
        "mild" to "偶尔口语",
        "rough" to "接地气粗口"
    )

    val penLevels: List<Triple<String, String, String>> = listOf(
        Triple("off", "关", "不注入额外笔法约束"),
        Triple("light", "轻", "只约束句长参差与最强套话"),
        Triple("normal", "标准（推荐）", "句长参差 + 感官细节 + 禁用常见机器腔 + 角色口吻"),
        Triple("strong", "强", "更粗粝自然，强制留白与生活细节，全章禁黑名单词")
    )

    fun penLevelLabel(level: String): String = HumanStyle.name(level)

    val characterStatuses: List<Pair<String, String>> = Knowledge.STATUSES.map { status ->
        status to Knowledge.statusLabel(status)
    }

    fun characterStatusLabel(status: String): String = Knowledge.statusLabel(status)

    val pacingBeats: List<Pair<String, String>> = Pacing.BEATS.indices.map { i ->
        Pacing.BEATS[i] to Pacing.BEAT_LABELS[i]
    }

    val pacingHooks: List<Pair<String, String>> = Pacing.HOOKS.indices.map { i ->
        Pacing.HOOKS[i] to Pacing.HOOK_LABELS[i]
    }

    fun planKindLabel(kind: String): String = PlanTree.label(kind)

    fun factKindLabel(kind: String): String = StoryState.kindLabel(kind)

    fun renderEditorStats(text: String): String = EditorTools.stats(text).render()

    val genres: List<String> = listOf(
        "都市", "玄幻", "悬疑", "言情", "科幻", "历史权谋",
        "武侠", "末世", "无限流", "校园", "职场商战", "怪谈灵异"
    )
}
