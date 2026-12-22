package com.basoncao.plantai.feature.encyclopedia

import java.text.Normalizer

/**
 * Bundled Vietnamese common-name dictionary for Explore search.
 *
 * GBIF indexes scientific names (and some English vernacular names), so a
 * Vietnamese common name such as "lưỡi hổ" finds nothing there. Each entry
 * maps the name people actually type to the accepted scientific name used
 * for the GBIF lookup. Cultivar groups without one accepted species map to
 * their genus instead of an invented species.
 */
data class CommonNameEntry(
    val commonName: String,
    val scientificNames: List<String>,
    val aliases: List<String> = emptyList()
)

data class CommonNameMatch(
    val entry: CommonNameEntry,
    val matchedName: String,
    val score: Int
)

object CommonNames {

    val entries: List<CommonNameEntry> = listOf(
        // ---- Cây trong nhà / cây cảnh ----
        entry("Lưỡi hổ", "Dracaena trifasciata", "Sansevieria trifasciata", "Lưỡi cọp"),
        entry("Kim tiền", "Zamioculcas zamiifolia", "Kim phát tài"),
        entry("Trầu bà vàng", "Epipremnum aureum", "Trầu bà"),
        entry("Trầu bà lá xẻ", "Monstera deliciosa"),
        entry("Phát tài", "Dracaena fragrans"),
        entry("Thiết mộc lan", "Dracaena fragrans"),
        entry("Ngọc ngân", "Aglaonema commutatum"),
        entry("Phú quý", "Aglaonema"),
        entry("Bạch mã hoàng tử", "Aglaonema"),
        entry("Đế vương", "Philodendron"),
        entry("Lan ý", "Spathiphyllum wallisii"),
        entry("Hồng môn", "Anthurium andraeanum"),
        entry("Vạn niên thanh", "Aglaonema modestum", "Dieffenbachia seguine"),
        entry("Cau tiểu trâm", "Chamaedorea elegans"),
        entry("Sung cảnh", "Ficus microcarpa"),
        entry("Si", "Ficus microcarpa"),
        entry("Sanh", "Ficus benjamina"),
        entry("Đa búp đỏ", "Ficus elastica"),
        entry("Bàng Singapore", "Ficus lyrata"),
        entry("Sen đá", "Echeveria"),
        entry("Xương rồng", "Cactaceae"),
        entry("Nha đam", "Aloe vera", "Lô hội"),
        entry("Dây nhện", "Chlorophytum comosum", "Cỏ lan chi"),
        entry("Kim ngân", "Pachira aquatica"),
        entry("Huyết dụ", "Cordyline fruticosa"),
        entry("Cọ cảnh", "Livistona chinensis", "Rhapis excelsa"),
        entry("Dương xỉ", "Nephrolepis exaltata"),
        entry("Đuôi công", "Goeppertia"),
        entry("Cau vàng", "Dypsis lutescens"),
        entry("Vạn tuế", "Cycas revoluta"),
        entry("Tùng la hán", "Podocarpus macrophyllus"),
        entry("Sống đời", "Kalanchoe blossfeldiana"),
        entry("Càng cua", "Schlumbergera truncata", "Tiểu quỳnh"),
        entry("Đinh lăng", "Polyscias fruticosa"),
        entry("Ngũ gia bì", "Heptapleurum arboricola"),
        entry("Lưỡi mèo", "Sansevieria"),
        entry("Trường sinh", "Peperomia obtusifolia"),
        entry("Cẩm nhung", "Fittonia albivenis"),
        entry("Thu hải đường", "Begonia"),
        entry("Lan chi", "Chlorophytum comosum"),

        // ---- Hoa ----
        entry("Hồng", "Rosa", "Hoa hồng"),
        entry("Lan hồ điệp", "Phalaenopsis"),
        entry("Cúc", "Chrysanthemum morifolium", "Hoa cúc"),
        entry("Hướng dương", "Helianthus annuus", "Hoa hướng dương"),
        entry("Tulip", "Tulipa gesneriana", "Hoa tulip", "Uất kim hương"),
        entry("Sen", "Nelumbo nucifera", "Hoa sen"),
        entry("Súng", "Nymphaea", "Hoa súng"),
        entry("Hoa giấy", "Bougainvillea glabra"),
        entry("Phượng vĩ", "Delonix regia", "Phượng", "Hoa phượng"),
        entry("Bằng lăng", "Lagerstroemia speciosa"),
        entry("Mai vàng", "Ochna integerrima", "Mai"),
        entry("Đào", "Prunus persica", "Hoa đào"),
        entry("Cẩm tú cầu", "Hydrangea macrophylla"),
        entry("Oải hương", "Lavandula angustifolia", "Lavender"),
        entry("Nhài", "Jasminum sambac", "Lài", "Hoa nhài", "Hoa lài"),
        entry("Sứ đại", "Plumeria rubra", "Hoa sứ"),
        entry("Sứ Thái", "Adenium obesum", "Sứ"),
        entry("Dạ yến thảo", "Petunia"),
        entry("Mười giờ", "Portulaca grandiflora", "Hoa mười giờ"),
        entry("Vạn thọ", "Tagetes erecta"),
        entry("Thược dược", "Dahlia"),
        entry("Đồng tiền", "Gerbera jamesonii", "Hoa đồng tiền"),
        entry("Hoa ly", "Lilium", "Lily", "Bách hợp"),
        entry("Lay ơn", "Gladiolus"),
        entry("Cẩm chướng", "Dianthus caryophyllus"),
        entry("Ngọc lan", "Magnolia alba"),
        entry("Hoa sữa", "Alstonia scholaris"),
        entry("Lộc vừng", "Barringtonia acutangula"),
        entry("Muồng hoàng yến", "Cassia fistula", "Osaka"),
        entry("Kèn hồng", "Tabebuia rosea"),
        entry("Chuông vàng", "Tecoma stans"),
        entry("Tường vi", "Lagerstroemia indica"),
        entry("Đỗ quyên", "Rhododendron"),
        entry("Trà my", "Camellia japonica"),
        entry("Lan", "Orchidaceae", "Hoa lan"),
        entry("Cát tường", "Eustoma grandiflorum"),
        entry("Diên vĩ", "Iris"),
        entry("Mẫu đơn", "Paeonia suffruticosa"),

        // ---- Cây ăn quả / thực phẩm / gia vị ----
        entry("Xoài", "Mangifera indica"),
        entry("Mít", "Artocarpus heterophyllus"),
        entry("Sầu riêng", "Durio zibethinus"),
        entry("Chôm chôm", "Nephelium lappaceum"),
        entry("Măng cụt", "Garcinia mangostana"),
        entry("Bơ", "Persea americana"),
        entry("Chuối", "Musa acuminata"),
        entry("Cam", "Citrus sinensis"),
        entry("Chanh", "Citrus aurantiifolia"),
        entry("Bưởi", "Citrus maxima"),
        entry("Quýt", "Citrus reticulata"),
        entry("Táo", "Malus domestica"),
        entry("Lê", "Pyrus pyrifolia", "Pyrus communis"),
        entry("Nho", "Vitis vinifera"),
        entry("Dâu tây", "Fragaria ananassa"),
        entry("Cà phê", "Coffea arabica", "Coffea canephora"),
        entry("Chè", "Camellia sinensis", "Trà"),
        entry("Tiêu", "Piper nigrum", "Hồ tiêu"),
        entry("Quế", "Cinnamomum cassia", "Cinnamomum verum"),
        entry("Gừng", "Zingiber officinale"),
        entry("Nghệ", "Curcuma longa"),
        entry("Sả", "Cymbopogon citratus"),
        entry("Húng quế", "Ocimum basilicum"),
        entry("Bạc hà", "Mentha arvensis", "Mentha piperita"),
        entry("Tía tô", "Perilla frutescens"),
        entry("Kinh giới", "Elsholtzia ciliata"),
        entry("Rau muống", "Ipomoea aquatica"),
        entry("Cải xanh", "Brassica juncea", "Cải"),
        entry("Cải ngọt", "Brassica rapa"),
        entry("Cà chua", "Solanum lycopersicum"),
        entry("Ớt", "Capsicum annuum"),
        entry("Dưa hấu", "Citrullus lanatus"),
        entry("Đu đủ", "Carica papaya"),
        entry("Ổi", "Psidium guajava"),
        entry("Nhãn", "Dimocarpus longan"),
        entry("Vải", "Litchi chinensis"),
        entry("Dừa", "Cocos nucifera"),
        entry("Mía", "Saccharum officinarum"),
        entry("Lúa", "Oryza sativa"),
        entry("Ngô", "Zea mays", "Bắp"),
        entry("Đậu xanh", "Vigna radiata"),
        entry("Đậu đen", "Vigna mungo"),
        entry("Đậu nành", "Glycine max", "Đậu tương"),
        entry("Đậu phộng", "Arachis hypogaea", "Lạc"),
        entry("Thanh long", "Selenicereus undatus"),
        entry("Na", "Annona squamosa", "Mãng cầu"),
        entry("Mãng cầu xiêm", "Annona muricata"),
        entry("Hồng xiêm", "Manilkara zapota"),
        entry("Vú sữa", "Chrysophyllum cainito"),
        entry("Khế", "Averrhoa carambola"),
        entry("Me", "Tamarindus indica"),
        entry("Cóc", "Spondias dulcis"),
        entry("Dứa", "Ananas comosus", "Thơm"),
        entry("Chanh dây", "Passiflora edulis", "Chanh leo"),
        entry("Kiwi", "Actinidia deliciosa"),
        entry("Mận", "Prunus salicina"),
        entry("Mơ", "Prunus mume"),
        entry("Hạt điều", "Anacardium occidentale", "Điều"),
        entry("Ca cao", "Theobroma cacao"),
        entry("Khoai lang", "Ipomoea batatas"),
        entry("Khoai tây", "Solanum tuberosum"),
        entry("Sắn", "Manihot esculenta", "Khoai mì"),
        entry("Cà rốt", "Daucus carota"),
        entry("Hành tây", "Allium cepa", "Hành"),
        entry("Tỏi", "Allium sativum"),
        entry("Bầu", "Lagenaria siceraria"),
        entry("Bí đỏ", "Cucurbita moschata"),
        entry("Mướp", "Luffa aegyptiaca"),
        entry("Khổ qua", "Momordica charantia", "Mướp đắng"),
        entry("Dưa leo", "Cucumis sativus", "Dưa chuột"),
        entry("Cà tím", "Solanum melongena"),
        entry("Rau má", "Centella asiatica"),
        entry("Ngò rí", "Coriandrum sativum", "Rau mùi"),
        entry("Thì là", "Anethum graveolens"),
        entry("Hồi", "Illicium verum", "Hoa hồi"),
        entry("Đinh hương", "Syzygium aromaticum"),
        entry("Nhục đậu khấu", "Myristica fragrans"),

        // ---- Cây bóng mát / cây thuốc / khác ----
        entry("Bàng", "Terminalia catappa"),
        entry("Xà cừ", "Khaya senegalensis"),
        entry("Sao đen", "Hopea odorata"),
        entry("Dầu rái", "Dipterocarpus alatus", "Dầu"),
        entry("Lim xanh", "Erythrophleum fordii", "Lim"),
        entry("Ngải cứu", "Artemisia vulgaris"),
        entry("Diếp cá", "Houttuynia cordata"),
        entry("Lá lốt", "Piper sarmentosum"),
        entry("Trầu không", "Piper betle", "Trầu"),
        entry("Cau", "Areca catechu"),
        entry("Cau vua", "Roystonea regia"),
        entry("Tre", "Bambusa"),
        entry("Trúc quân tử", "Bambusa multiplex", "Trúc"),
        entry("Me tây", "Samanea saman", "Còng"),
        entry("Keo", "Acacia"),
        entry("Bạch đàn", "Eucalyptus"),
        entry("Thông", "Pinus"),
        entry("Cam thảo", "Glycyrrhiza uralensis"),
        entry("Nhân sâm", "Panax ginseng"),
        entry("Tam thất", "Panax notoginseng"),
        entry("Hà thủ ô", "Fallopia multiflora"),
        entry("Ích mẫu", "Leonurus japonicus"),
        entry("Hương nhu", "Ocimum tenuiflorum"),
        entry("Trầm hương", "Aquilaria crassna"),
        entry("Đàn hương", "Santalum album"),
        entry("Sâm cau", "Curculigo orchioides"),
        entry("Ba kích", "Morinda officinalis"),
        entry("Đương quy", "Angelica sinensis"),
        entry("Hoàng kỳ", "Astragalus mongholicus"),
        entry("Dây thìa canh", "Gymnema sylvestre"),

        // ---- Bổ sung từ nguồn tiếng Việt đã kiểm chứng ----
        // Bớp bớp: tiêu đề bài Wikipedia tiếng Việt cho Chromolaena odorata.
        entry("Bớp bớp", "Chromolaena odorata", "Cỏ Lào"),
        // Kiều hùng đầu đỏ: danh sách cây xanh đô thị TP.HCM của
        // Trường Đại học Nông Lâm TP.HCM (Calliandra haematocephala);
        // GBIF và Wikipedia tiếng Việt chưa có tên Việt cho loài này.
        entry(
            "Kiều hùng đầu đỏ", "Calliandra haematocephala",
            "Kiều hùng", "Điệp lào"
        )
    )

    private fun entry(
        commonName: String,
        vararg names: String
    ): CommonNameEntry {
        // Scientific names are the Latin-looking arguments; Vietnamese
        // aliases are told apart by containing non-ASCII letters or by
        // being a known plain alias handled below.
        val scientific = names.filter { isScientificName(it) }
        val aliases = names.filterNot { isScientificName(it) }
        return CommonNameEntry(commonName, scientific, aliases)
    }

    private fun isScientificName(value: String): Boolean {
        if (value.any { it.code > 127 }) return false
        // Capitalized English/Vietnamese aliases, not Latin names.
        if (value in setOf("Lavender", "Lily", "Osaka")) return false
        if (value.startsWith("Hoa ")) return false
        val words = value.split(' ')
        if (words.size == 1) {
            // Single-word scientific names are capitalized genus/family.
            return value.first().isUpperCase() && value.drop(1).all { it.isLowerCase() }
        }
        return words.first().first().isUpperCase() &&
            words.drop(1).all { word -> word.all { it.isLowerCase() } }
    }

    /** Lowercase, strip Vietnamese diacritics, collapse whitespace. */
    fun normalize(text: String): String {
        val lowered = text.lowercase().replace('đ', 'd')
        val decomposed = Normalizer.normalize(lowered, Normalizer.Form.NFD)
        val withoutMarks = decomposed.replace(Regex("\\p{Mn}+"), "")
        return withoutMarks
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
            .replace(Regex(" +"), " ")
    }

    /**
     * Reverse lookup: Vietnamese common name for a scientific name
     * (accepted name or synonym). Exact full-name match only, so a
     * genus-level entry ("Phú quý" -> Aglaonema) is never claimed for
     * an arbitrary species in that genus. Authorship after the
     * binomial ("Calliandra haematocephala Hassk.") is ignored.
     */
    fun reverseLookup(scientificNames: List<String>): String? {
        val targets = scientificNames
            .map { canonicalScientific(it) }
            .filter { it.isNotBlank() }
            .toSet()
        if (targets.isEmpty()) return null
        for (entry in entries) {
            if (entry.scientificNames.any {
                    canonicalScientific(it) in targets
                }
            ) {
                return entry.commonName
            }
        }
        return null
    }

    /** "Genus species Author" -> "genus species"; "Genus" -> "genus". */
    fun canonicalScientific(name: String): String {
        val words = name.trim().split(Regex("\\s+"))
            .filter { it.isNotBlank() }
        if (words.isEmpty()) return ""
        val genus = words.first().trim('(', ')', ',')
        val epithet = words.getOrNull(1)
            ?.takeIf { word ->
                word.all { it.isLowerCase() || it == '-' } &&
                    word !in setOf("var.", "subsp.", "f.")
            }
        return listOfNotNull(genus, epithet)
            .joinToString(" ").lowercase()
    }

    /**
     * Match a user query against the dictionary. Exact name wins, then a
     * name fully contained in the query ("cay luoi ho"), then a query
     * contained in a longer name ("trau ba" also surfaces "trầu bà lá xẻ"
     * below the exact "trầu bà"), then strong token overlap.
     */
    fun match(query: String, limit: Int = 6): List<CommonNameMatch> {
        var normalizedQuery = normalize(query)
        if (normalizedQuery.isBlank()) return emptyList()
        // "cây lưỡi hổ" / "hoa hồng" mean the same as the bare name.
        val queryWords = normalizedQuery.split(' ')
        if (queryWords.size > 1 && queryWords.first() in setOf("cay", "hoa")) {
            normalizedQuery = queryWords.drop(1).joinToString(" ")
        }
        val queryTokens = normalizedQuery.split(' ').toSet()

        val matches = mutableListOf<CommonNameMatch>()
        for (entry in entries) {
            var best: CommonNameMatch? = null
            for (name in listOf(entry.commonName) + entry.aliases) {
                val normalizedName = normalize(name)
                if (normalizedName.isBlank()) continue
                val nameTokens = normalizedName.split(' ').toSet()
                val score = when {
                    normalizedName == normalizedQuery -> 100
                    nameTokens.size >= 2 && queryTokens.containsAll(nameTokens) ->
                        80 + nameTokens.size
                    normalizedQuery.length >= 3 &&
                        (" $normalizedName ").contains(" $normalizedQuery ") ->
                        60 + normalizedQuery.length
                    else -> {
                        val overlap = queryTokens.intersect(nameTokens).size
                        if (overlap > 0 &&
                            overlap.toDouble() / nameTokens.size > 0.5 &&
                            overlap.toDouble() / queryTokens.size > 0.5
                        ) {
                            40 + overlap
                        } else {
                            0
                        }
                    }
                }
                if (score > 0 && (best == null || score > best.score)) {
                    best = CommonNameMatch(entry, name, score)
                }
            }
            best?.let { matches.add(it) }
        }
        return matches
            .sortedWith(
                compareByDescending<CommonNameMatch> { it.score }
                    .thenBy { normalize(it.entry.commonName).length }
            )
            .take(limit)
    }
}
