package com.koreansignswipe.fixtures

import com.koreansignswipe.domain.model.AssetId
import com.koreansignswipe.domain.model.Card
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.Category
import com.koreansignswipe.domain.model.CategoryId
import com.koreansignswipe.domain.model.LocationId

/** The 20 prototype cards from src/content.js (the code index.html embeds), language independent. */
object FixtureCards {
    val FOOD = CategoryId("food")
    val SHOPS = CategoryId("shops")
    val PLACES = CategoryId("places")

    val categories = listOf(
        Category(FOOD, AssetId("g01")),
        Category(SHOPS, AssetId("g11")),
        Category(PLACES, AssetId("g15")),
    )

    val all: List<Card> = listOf(
        card("g01", FOOD, "커피", "ikseon-dong-seoul"),
        card("g02", FOOD, "빵집", "seongsu-seoul"),
        card("g03", FOOD, "떡볶이", "hongdae-seoul"),
        card("g04", FOOD, "김밥", "gwangjang-market-seoul"),
        card("g05", FOOD, "국수", "myeongdong-seoul"),
        card("g06", FOOD, "비빔밥", "hanok-village-jeonju"),
        card("g07", FOOD, "만두", "haeundae-market-busan"),
        card("g08", FOOD, "삼겹살", "market-streets-jeju"),
        card("g09", FOOD, "찻집", "insadong-seoul"),
        card("g10", FOOD, "횟집", "jagalchi-busan"),
        card("g11", SHOPS, "서점", "hwangnidan-gil-gyeongju"),
        card("g12", SHOPS, "소품샵", "gamcheon-busan"),
        card("g13", SHOPS, "기념품", "dongmun-market-jeju"),
        card("g14", SHOPS, "사진관", "hongdae-seoul"),
        card("g15", PLACES, "한복대여", "seochon-seoul"),
        card("g16", SHOPS, "편의점", "haeundae-busan"),
        card("g17", SHOPS, "약국", "myeongdong-seoul"),
        card("g18", PLACES, "게스트하우스", "hanok-streets-seoul"),
        card("g19", SHOPS, "꽃집", "mangwon-seoul"),
        card("g20", PLACES, "공방", "hanok-streets-jeonju"),
    )

    fun id(raw: String) = CardId(raw)

    fun byCategory(categoryId: CategoryId): List<Card> = all.filter { it.categoryId == categoryId }

    /** [count] synthetic cards `c00`, `c01`, ... for size boundaries the real catalog cannot reach. */
    fun synthetic(count: Int, categoryId: CategoryId = CategoryId("synthetic")): List<Card> = List(count) { index ->
        val raw = "c" + index.toString().padStart(2, '0')
        Card(CardId(raw), categoryId, raw, AssetId(raw), LocationId("nowhere"))
    }

    private fun card(raw: String, categoryId: CategoryId, korean: String, location: String) =
        Card(CardId(raw), categoryId, korean, AssetId(raw), LocationId(location))
}
