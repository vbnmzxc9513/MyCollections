package com.mycollections.app

import com.mycollections.app.data.model.DefaultCategories
import com.mycollections.app.data.share.CategorySuggester
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CategorySuggesterTest {

    @Test
    fun suggestsExpectedCategoriesFromChineseAndEnglishKeywords() {
        val cats = DefaultCategories.INITIAL_LIST
        assertEquals("羽球", CategorySuggester.suggest("雙打網前殺球與步伐拆解", availableCategories = cats))
        assertEquals("健身", CategorySuggester.suggest("胸推與深蹲肌肥大課表", availableCategories = cats))
        assertEquals("滑雪", CategorySuggester.suggest("Niseko 單板粉雪 carving 教學", availableCategories = cats))
        assertEquals("福岡", CategorySuggester.suggest("博多天神必吃明太子與屋台攻略", availableCategories = cats))
        assertEquals("美食", CategorySuggester.suggest("台北巷弄隱藏版拉麵與手沖咖啡廳", availableCategories = cats))
        assertEquals("思考 / Mind", CategorySuggester.suggest("建立穩定心態與減少內耗的哲學筆記", availableCategories = cats))
    }

    @Test
    fun suggestsCustomUserCategoryByDirectNameMatch() {
        val cats = DefaultCategories.INITIAL_LIST + "露營"
        assertEquals("露營", CategorySuggester.suggest("新手露營裝備清單推薦", availableCategories = cats))
    }

    @Test
    fun returnsNullWhenNoKeywordsMatch() {
        assertNull(CategorySuggester.suggest("今天天氣真不錯", availableCategories = DefaultCategories.INITIAL_LIST))
    }
}
