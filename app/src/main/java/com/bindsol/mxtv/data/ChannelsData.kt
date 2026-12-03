package com.bindsol.mxtv.data

object ChannelsData {
    val ALL_CATEGORIES: List<Category> = listOf(
        Category(
            id = "business",
            name = "Business",
            channels = listOf(
                Channel("CNBC Awaaz", "https://n18syndication.akamaized.net/bpk-tv/CNBC_Awaaz_NW18_MOB/output01/master.m3u8", "West", null),
                Channel("Zee Business", "https://dwby15d04agvq.cloudfront.net/index_5.m3u8", "South", null),
                Channel("NDTV Profit", "https://ndtvprofit.akamaized.net/hls/live/2107404/ndtvprofit/chunklist_5.m3u8", "East", null),
                Channel("CNBC TV18", "https://n18syndication.akamaized.net/bpk-tv/CNBC_Tv18_Prime_HD_NW18_MOB/output01/index.m3u8", "NE", null),
                Channel("CNBC Bajar", "https://n18syndication.akamaized.net/bpk-tv/CNBC_Bazaar_NW18_MOB/output01/master.m3u8", "SE", null)
            )
        ),
        Category(
            id = "hindi",
            name = "Hindi",
            channels = listOf(
                Channel("Aaj Tak", "https://feeds.intoday.in/aajtak/api/aajtakhd/master.m3u8", "NE", null),
                Channel("Zee News", "https://dknttpxmr0dwf.cloudfront.net/index_57.m3u8", "SE", null),
                Channel("Times Now Navbharat", "https://raw.githubusercontent.com/amazeyourself/adaptive-streams/refs/heads/main/streams/in/YuppTV/TimesNowNavbharat.m3u8", "SW", null),
                Channel("DD News", "https://d3qs3d2rkhfqrt.cloudfront.net/out/v1/0811cd8c37ca4c409d5385a6cd2fa18b/index.m3u8", "NW", null),
                Channel("TV9 Bharatvarsh", "https://dyjmyiv3bp2ez.cloudfront.net/pub-iotv9hinjzgtpe/liveabr/playlist.m3u8", "NE", null),
                Channel("Republic Hindi", "https://d2lk5u59tns74c.cloudfront.net/out/v1/7e8b490d6b9c4013a3e3e874aa352212/index.m3u8", "West", null),
                Channel("Zoom", "https://dai.google.com/linear/hls/event/JCAm25qkRXiKcK1AJMlvKQ/master.m3u8", "NE", "https://jiotvimages.cdn.jio.com/dare_images/images/Zoom.png")
            )
        ),
        Category(
            id = "english",
            name = "English",
            channels = listOf(
                Channel("WION", "http://vg-zeefta.akamaized.net/ptnr-yupptv/title-wion/v1/master/611d79b11b77e2f571934fd80ca1413453772ac7/20c3c0d9-0256-43fe-bca6-70fdd490b957/main.m3u8", "NE", null),
                Channel("Republic World", "https://samsung-republictv.amagi.tv/ts-ap-s1-n1/playlist/samsungin-republictv-samsungindia/playlist.m3u8", "NW", null),
                Channel("Bloomberg Asia", "https://www.bloomberg.com/media-manifest/streams/asia.m3u8", "East", null),
                Channel("Bloomberg USA", "http://23.237.104.106:8080/USA_BLOOMBERG/index.m3u8", "North", null),
                Channel("CNBC UK", "https://amg01079-nbcuuk-amg01079c2-samsung-gb-1258.playouts.now.amagi.tv/playlist.m3u8", "NW", null),
                Channel("CNN News18", "https://n18syndication.akamaized.net/bpk-tv/CNN_News18_NW18_MOB/output01/master.m3u8", "SW", null)
            )
        ),
        Category(
            id = "gujarati",
            name = "Gujarati",
            channels = listOf(
                Channel("ABP Asmita", "https://d2l4ar6y3mrs4k.cloudfront.net/live-streaming/asmita-livetv/master.m3u8", "SE", null),
                Channel("News18 Gujarati", "https://n18syndication.akamaized.net/bpk-tv/News18_Gujarati_NW18_MOB/output01/master.m3u8", "NE", null),
                Channel("Gujarat First", "https://mumt03.tangotv.in/Dsly5z3HGUJARATFIRST/index.m3u8", "West", null),
                Channel("TV9 Gujarati", "https://d2l4ar6y3mrs4k.cloudfront.net/live-streaming/asmita-livetv/master.m3u8", "East", null)
            )
        ),
        Category(
            id = "rajasthani",
            name = "Rajasthani",
            channels = listOf(
                Channel("News18 Rajasthan", "https://n18syndication.akamaized.net/bpk-tv/News18_Rajasthan_NW18_MOB/output01/master.m3u8", "NW", null),
                Channel("Zee Rajasthan", "https://vg-zeefta.akamaized.net/ptnr-yupptv/title-zeerajashthannews/v1/master/611d79b11b77e2f571934fd80ca1413453772ac7/8e864b9a-1681-41a0-99a6-387490bc5b24/main.m3u8", "West", null),
                Channel("NDTV Rajasthan", "https://ndtvregional.akamaized.net/hls/live/2102726-b/ndtvraj/master_1.m3u8", "North", null),
                Channel("DD Rajasthan", "https://cdn-1.pishow.tv/live/34/master.m3u8", "East", null)
            )
        ),
        Category(
            id = "music",
            name = "Music",
            channels = listOf(
                Channel("9X Jalwa", "https://wiselp.wiseplayout.com/9X_Jalwa/master.m3u8", "SE", null),
                Channel("9X Jhakaas", "https://wiselp.wiseplayout.com/9X_Jhakaas/master.m3u8", "NE", null),
                Channel("9X Tashan", "https://wiselp.wiseplayout.com/9X_Tashan/master.m3u8", "SW", null)
            )
        ),
        Category(
            id = "internation_moviz",
            name = "Internation Moviz",
            channels = listOf(
                Channel("36 TV Huacho", "https://live-evg10.tv360.bitel.com.pe/bitel/36tvSRT/playlist.m3u8", "West", null),
                Channel("Pluto Movies 1", "https://jmp2.uk/plu-5c5c3b948002db3c3e0b262e.m3u8", "North", null),
                Channel("Romance LA", "https://jmp2.uk/plu-5dd7ea2aeab5230009986735.m3u8", "NE", null),
                Channel("Movies GB", "https://jmp2.uk/plu-5ad8d3a31b95267e225e4e09.m3u8", "South", null),
                Channel("TV Romance", "https://jmp2.uk/plu-5a66795ef91fef2c7031c599.m3u8", "East", null),
                Channel("Conspiracy", "https://jmp2.uk/plu-5d4ae94ef1a1bbb350ca41bb.m3u8", "West", null),
                Channel("Cult", "https://jmp2.uk/plu-5c665db3e6c01b72c4977bc2.m3u8", "North", null),
                Channel("Romantici", "https://jmp2.uk/plu-608aa4a4cc92820007b663af.m3u8", "South", null),
                Channel("TDM", "https://video01.brascast.com/juan6318/juan6318/playlist.m3u8", "SW", null)
            )
        ),
        Category(
            id = "international_news",
            name = "International News",
            channels = listOf(
                Channel("Press TV", "https://presstv.ir/Live/hls/live.m3u8", "West", null),
                Channel("cmac1", "https://reflect-vod-cmac.cablecast.tv/live-11/live/stream-1/live.m3u8", "NW", null),
                Channel("WION", "http://vg-zeefta.akamaized.net/ptnr-yupptv/title-wion/v1/master/611d79b11b77e2f571934fd80ca1413453772ac7/20c3c0d9-0256-43fe-bca6-70fdd490b957/main.m3u8", "NE", null),
                Channel("Bloomberg Asia", "https://www.bloomberg.com/media-manifest/streams/asia.m3u8", "East", null),
                Channel("CNBC UK", "https://amg01079-nbcuuk-amg01079c2-samsung-gb-1258.playouts.now.amagi.tv/playlist.m3u8", "NW", null)
            )
        ),
        Category(
            id = "lifestyle",
            name = "Lifestyle",
            channels = listOf(
                Channel("Global Fashion", "https://pubgfc.teleosmedia.com/linear/globalfashionchannel/globalfashionchannel/playlist.m3u8", "NE", null),
                Channel("FashionTV Paris", "https://edge-fast3.evrideo.tv/bfdbb576-83f7-11f0-9f89-0200170e3e04_1000028043_HLS/manifest.m3u8", "SE", null),
                Channel("FashionBox", "https://dash2.antik.sk/live/test_fashionbox_medium_atk/playlist.m3u8", "SW", null),
                Channel("FashionTV Secrets", "https://ssai.aniview.com/api/v1/hls/stream.m3u8?AVS_SSAIID=67c0c39764ad6f7dab07aa0b&AV_CLIENT_SECTION=ftv_secrets&content_livestream=1", "NW", null),
                Channel("Kaloopy TV (1080p)", "https://kaloopy-live.b-cdn.net/hls/live.m3u8", "North", null)
            )
        ),
        Category(
            id = "informative",
            name = "Informative",
            channels = listOf(
                Channel("Docubay", "https://cc-mgr91yrk4pehy.akamaized.net/v1/master/3722c60a815c199d9c0ef36c5b73da68a62b09d1/cc-mgr91yrk4pehy/playlist.m3u8", "South", null)
            )
        ),
        Category(
            id = "pluto_horror",
            name = "Pluto Horror",
            channels = listOf(
                Channel("Horror", "https://jmp2.uk/plu-685041d936c9361b1921c26c.m3u8", "West", null),
                Channel("Horror US", "https://jmp2.uk/plu-569546031a619b8f07ce6e25.m3u8", "East", null),
                Channel("Sweden", "https://jmp2.uk/plu-63a19e1b9ab2df0007bef7a7.m3u8", "North", null)
            )
        ),
        Category(
            id = "nur",
            name = "Nur",
            channels = listOf(
                Channel("Dating UK", "https://jmp2.uk/plu-692edd6bdb8695f63e14f3b9.m3u8", "East", null),
                Channel("Dating Disasters", "https://jmp2.uk/plu-651f239d9c7aeb0008286823.m3u8", "North", null),
                Channel("MTV Dating CA", "https://jmp2.uk/plu-64f8a0c230ab3300084369b8.m3u8", "North", null),
                Channel("MTV Dating LatAm", "https://jmp2.uk/plu-6851b909954170e0128bc71d.m3u8", "NE", null)
            )
        ),
        Category(
            id = "para",
            name = "Para",
            channels = listOf(
                Channel("Para US", "https://jmp2.uk/plu-5adf96e3e738977e2c31cb04.m3u8", "North", null),
                Channel("Para CA", "https://jmp2.uk/plu-5adf96e3e738977e2c31cb04.m3u8", "South", null)
            )
        )
    )
}
