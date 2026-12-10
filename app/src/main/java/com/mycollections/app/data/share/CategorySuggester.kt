package com.mycollections.app.data.share

/**
 * Suggests a topic category from keywords in title, author, notes, or URL.
 * Returns null if no confident match is found (so the item remains in Inbox).
 */
object CategorySuggester {

    private val KEYWORD_RULES: Map<String, List<String>> = mapOf(
        "羽球" to listOf(
            "羽球", "羽毛球", "badminton", "殺球", "網前", "高遠球", "切球", "平抽",
            "雙打", "單打", "球拍", "羽球拍", "yonex", "victor", "bwf", "戴資穎",
            "周天成", "李洋", "王齊麟", "麟洋", "步伐", "握拍", "拉吊"
        ),
        "健身" to listOf(
            "健身", "重訓", "肌肥大", "增肌", "減脂", "深蹲", "硬舉", "臥推", "胸推",
            "引體向上", "肩推", "二頭", "三頭", "背肌", "核心", "體態", "有氧", "健力",
            "蛋白質", "乳清", "workout", "fitness", "gym", "hypertrophy", "squat",
            "deadlift", "bench press", "calisthenics", "mobility", "伸展", "熱身"
        ),
        "滑雪" to listOf(
            "滑雪", "單板", "雙板", "雪場", "粉雪", "刻滑", "換刃", "雪具", "雪票",
            "二世谷", "白馬", "越後湯澤", "藏王", "野澤", "富良野", "留壽都",
            "snowboard", "ski", "skiing", "niseko", "hakuba", "powder", "carving", "gondola"
        ),
        "福岡" to listOf(
            "福岡", "博多", "天神", "中洲", "糸島", "太宰府", "九州", "由布院",
            "門司港", "明太子", "屋台", "運河城", "fukuoka", "hakata", "tenjin", "kyushu"
        ),
        "美食" to listOf(
            "美食", "餐廳", "咖啡廳", "咖啡", "拉麵", "燒肉", "壽司", "火鍋", "甜點",
            "食譜", "料理", "必吃", "探店", "小吃", "居酒屋", "早午餐", "麵包", "蛋糕",
            "牛肉麵", "小吃", "夜市", "food", "recipe", "cafe", "ramen", "sushi", "brunch",
            "bakery", "restaurant", "yummy", "好吃", "美味"
        ),
        "旅行" to listOf(
            "旅行", "旅遊", "自由行", "行程", "住宿", "飯店", "民宿", "機票", "景點",
            "攻略", "秘境", "沖繩", "東京", "大阪", "京都", "北海道", "日本", "韓國",
            "歐洲", "出國", "travel", "trip", "hotel", "itinerary", "flight", "vacation"
        ),
        "學習" to listOf(
            "學習", "教學", "筆記", "英文", "日文", "程式", "課程", "書單", "閱讀",
            "投資", "理財", "效率", "工具", "技巧", "ai", "chatgpt", "claude", "gemini",
            "python", "kotlin", "android", "tutorial", "learning", "study", "coding", "guide"
        ),
        "思考 / Mind" to listOf(
            "思考", "心態", "心理", "哲學", "冥想", "自我成長", "習慣", "人際", "情緒",
            "職涯", "人生", "觀點", "思維", "覺察", "內耗", "專注", "mind", "mindset",
            "philosophy", "stoic", "psychology", "reflection", "meditation", "mental"
        )
    )

    fun suggest(
        title: String,
        authorName: String = "",
        authorUsername: String = "",
        notes: String = "",
        url: String = "",
        availableCategories: List<String> = KEYWORD_RULES.keys.toList()
    ): String? {
        val corpus = listOf(title, authorName, authorUsername, notes, url)
            .joinToString(" ")
            .lowercase()

        if (corpus.isBlank()) return null

        val scores = mutableMapOf<String, Int>()

        // 1. Score known keyword rules (preferring categories that exist in user's library)
        for ((category, keywords) in KEYWORD_RULES) {
            val matchedCategory = availableCategories.firstOrNull {
                it.equals(category, ignoreCase = true)
            } ?: category

            var score = 0
            for (keyword in keywords) {
                val kw = keyword.lowercase()
                if (isWordMatch(corpus, kw)) {
                    score += if (kw.length >= 4) 3 else 2
                }
            }
            if (score > 0) {
                scores[matchedCategory] = (scores[matchedCategory] ?: 0) + score
            }
        }

        // 2. Direct name matching for custom user categories
        for (customCat in availableCategories) {
            if (customCat.isBlank()) continue
            val normalized = customCat.trim().lowercase()
            if (normalized.length >= 2 && corpus.contains(normalized)) {
                scores[customCat] = (scores[customCat] ?: 0) + 4
            }
        }

        // Boost 福岡 over generic 美食/旅行 if 福岡 explicitly appears
        val topEntry = scores.entries.maxByOrNull { it.value } ?: return null
        return if (topEntry.value >= 2) topEntry.key else null
    }

    private fun isWordMatch(corpus: String, keyword: String): Boolean {
        // For short ASCII keywords like "ai" or "ski", check word boundaries so "main" doesn't match "ai"
        val isAsciiOnly = keyword.all { it.code < 128 }
        return if (isAsciiOnly && keyword.length <= 3) {
            Regex("""(?<![a-z0-9])${Regex.escape(keyword)}(?![a-z0-9])""").containsMatchIn(corpus)
        } else {
            corpus.contains(keyword)
        }
    }
}
