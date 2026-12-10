package com.mycollections.app.data.model

data class CategoryInfo(
    val name: String,
    val sortOrder: Int = 0,
    val itemCount: Int = 0
)

object DefaultCategories {
    val INITIAL_LIST: List<String> = listOf(
        "羽球",
        "健身",
        "滑雪",
        "福岡",
        "美食",
        "旅行",
        "學習",
        "思考 / Mind"
    )

    val QUICK_CHIPS: List<String> = listOf(
        "羽球",
        "健身",
        "滑雪",
        "福岡",
        "美食"
    )
}
