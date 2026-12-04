package com.example.tts

import com.example.model.Voice

object SpanishVoicesCatalog {

    val countryFlags: Map<String, String> = mapOf(
        "Argentina" to "\uD83C\uDDE6\uD83C\uDDF7",
        "Bolivia" to "\uD83C\uDDE7\uD83C\uDDF4",
        "Chile" to "\uD83C\uDDE8\uD83C\uDDF1",
        "Colombia" to "\uD83C\uDDE8\uD83C\uDDF4",
        "Costa Rica" to "\uD83C\uDDE8\uD83C\uDDF7",
        "Cuba" to "\uD83C\uDDE8\uD83C\uDDFA",
        "Rep. Dominicana" to "\uD83C\uDDE9\uD83C\uDDF4",
        "Ecuador" to "\uD83C\uDDEA\uD83C\uDDE8",
        "España" to "\uD83C\uDDEA\uD83C\uDDF8",
        "Guinea Ecuat." to "\uD83C\uDDEC\uD83C\uDDF6",
        "Guatemala" to "\uD83C\uDDEC\uD83C\uDDF9",
        "Honduras" to "\uD83C\uDDED\uD83C\uDDF3",
        "México" to "\uD83C\uDDF2\uD83C\uDDFD",
        "Nicaragua" to "\uD83C\uDDF3\uD83C\uDDEE",
        "Panamá" to "\uD83C\uDDF5\uD83C\uDDE6",
        "Perú" to "\uD83C\uDDF5\uD83C\uDDEA",
        "Puerto Rico" to "\uD83C\uDDF5\uD83C\uDDF7",
        "Paraguay" to "\uD83C\uDDF5\uD83C\uDDFE",
        "El Salvador" to "\uD83C\uDDF8\uD83C\uDDFB",
        "EE.UU." to "\uD83C\uDDFA\uD83C\uDDF8",
        "Uruguay" to "\uD83C\uDDFA\uD83C\uDDFE",
        "Venezuela" to "\uD83C\uDDFB\uD83C\uDDEA"
    )

    val defaultCharacterNames: Map<String, String> = mapOf(
        "narrator" to "Narrador / Títulos",
        "{{@dlg1}}" to "Jorge",
        "{{@dlg2}}" to "Gerardo",
        "{{@dlg3}}" to "Dalia",
        "{{@dlg4}}" to "Gonzalo",
        "{{@dlg5}}" to "Camila",
        "{{@dlg6}}" to "Tomás"
    )

    private val rawVoices: List<Pair<String, String>> = listOf(
        "es-AR-ElenaNeural" to "Argentina - Elena",
        "es-AR-TomasNeural" to "Argentina - Tomas",
        "es-BO-SofiaNeural" to "Bolivia - Sofia",
        "es-BO-MarceloNeural" to "Bolivia - Marcelo",
        "es-CL-CatalinaNeural" to "Chile - Catalina",
        "es-CL-LorenzoNeural" to "Chile - Lorenzo",
        "es-CO-SalomeNeural" to "Colombia - Salome",
        "es-CO-GonzaloNeural" to "Colombia - Gonzalo",
        "es-CR-MariaNeural" to "Costa Rica - Maria",
        "es-CR-JuanNeural" to "Costa Rica - Juan",
        "es-CU-BelkysNeural" to "Cuba - Belkys",
        "es-CU-ManuelNeural" to "Cuba - Manuel",
        "es-DO-RamonaNeural" to "Rep. Dominicana - Ramona",
        "es-DO-EmilioNeural" to "Rep. Dominicana - Emilio",
        "es-EC-AndreaNeural" to "Ecuador - Andrea",
        "es-EC-LuisNeural" to "Ecuador - Luis",
        "es-ES-ElviraNeural" to "España - Elvira",
        "es-ES-AlvaroNeural" to "España - Alvaro",
        "es-ES-XimenaNeural" to "España - Ximena",
        "es-GQ-TeresaNeural" to "Guinea Ecuat. - Teresa",
        "es-GQ-JavierNeural" to "Guinea Ecuat. - Javier",
        "es-GT-MartaNeural" to "Guatemala - Marta",
        "es-GT-AndresNeural" to "Guatemala - Andres",
        "es-HN-KarlaNeural" to "Honduras - Karla",
        "es-HN-CarlosNeural" to "Honduras - Carlos",
        "es-MX-DaliaNeural" to "México - Dalia",
        "es-MX-JorgeNeural" to "México - Jorge",
        "es-NI-YolandaNeural" to "Nicaragua - Yolanda",
        "es-NI-FedericoNeural" to "Nicaragua - Federico",
        "es-PA-MargaritaNeural" to "Panamá - Margarita",
        "es-PA-RobertoNeural" to "Panamá - Roberto",
        "es-PE-CamilaNeural" to "Perú - Camila",
        "es-PE-AlexNeural" to "Perú - Alex",
        "es-PR-KarinaNeural" to "Puerto Rico - Karina",
        "es-PR-VictorNeural" to "Puerto Rico - Víctor",
        "es-PY-TaniaNeural" to "Paraguay - Tania",
        "es-PY-MarioNeural" to "Paraguay - Mario",
        "es-SV-LorenaNeural" to "El Salvador - Lorena",
        "es-SV-RodrigoNeural" to "El Salvador - Rodrigo",
        "es-US-PalomaNeural" to "EE.UU. - Paloma",
        "es-US-AlonsoNeural" to "EE.UU. - Alonso",
        "es-UY-ValentinaNeural" to "Uruguay - Valentina",
        "es-UY-MateoNeural" to "Uruguay - Mateo",
        "es-VE-PaolaNeural" to "Venezuela - Paola",
        "es-VE-SebastianNeural" to "Venezuela - Sebastián"
    )

    private val maleNames = listOf(
        "tomas", "marcelo", "lorenzo", "gonzalo", "juan", "manuel", "emilio", "luis",
        "alvaro", "arnau", "dario", "elias", "nil", "saul", "teo", "pablo", "javier",
        "andres", "carlos", "jorge", "cecilio", "gerardo", "liberto", "luciano",
        "pelayo", "yago", "raul", "federico", "roberto", "alex", "victor", "víctor", "mario",
        "rodrigo", "alonso", "mateo", "sebastian", "sebastián"
    )

    val voices: List<Voice> by lazy {
        rawVoices.map { (code, fullName) ->
            val parts = fullName.split(" - ")
            val country = parts.getOrNull(0)?.trim() ?: "España"
            val name = parts.getOrNull(1)?.trim() ?: code
            val lowerName = name.lowercase()
            val gender = if (maleNames.any { lowerName.contains(it) }) "male" else "female"
            val locale = Regex("^([a-z]{2}-[A-Z]{2})").find(code)?.groupValues?.get(1) ?: "es-ES"
            Voice(
                code = code,
                name = name,
                country = country,
                gender = gender,
                locale = locale,
                fullName = fullName
            )
        }
    }

    fun flagFor(country: String): String = countryFlags[country] ?: "\uD83C\uDFF3\uFE0F"

    fun defaultVoice(): Voice =
        voices.find { it.code == "es-MX-JorgeNeural" } ?: voices.first()
}
