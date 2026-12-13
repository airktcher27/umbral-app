// Paleta del estilo Sobrio (diseno-apps 1.0.0) para Jetpack Compose.
// Generado por herramientas/generar_temas.py: no lo edites a mano.
package io.github.airktcher27.umbral

import androidx.compose.ui.graphics.Color

data class SobrioColores(
    val bg: Color,
    val surface: Color,
    val surface2: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val highlight: Color,
    val warm: Color,
    val ok: Color,
    val alert: Color,
    val rail: Color,
    val onRail: Color,
    val tarjeta1: Color,
    val tarjeta2: Color,
    val tarjeta3: Color,
    val tarjeta4: Color,
    val tintaTarjeta: Color,
    val tintaTarjetaSuave: Color,
)

object Sobrio {
    const val TONO_POR_DEFECTO = "azul"
    val nombres = mapOf(
        "grafito" to "Grafito",
        "azul" to "Azul",
        "turquesa" to "Turquesa",
        "verde" to "Verde",
        "amarillo" to "Amarillo",
        "naranja" to "Naranja",
        "rojo" to "Rojo",
        "rosa" to "Rosa",
        "morado" to "Morado",
        "cafe" to "Café",
        "lila" to "Lila",
        "dorado" to "Dorado",
    )

    private val tonos: Map<String, Map<String, SobrioColores>> = mapOf(
        "grafito" to mapOf(
            "claro" to SobrioColores(Color(0xFFF3F3F4), Color(0xFFFFFFFF), Color(0xFFE8E9EB), Color(0xFF1A1B1B), Color(0xFF626364), Color(0xFFE2E3E3), Color(0xFF6A6F76), Color(0xFFFFFFFF), Color(0xFFE4E6E9), Color(0xFFB3B8BE), Color(0xFFF8EDC4), Color(0xFF2F7A4B), Color(0xFFB4412C), Color(0xFF161617), Color(0xFFF4F5F7), Color(0xFFDBE6F4), Color(0xFFEBDEFB), Color(0xFFCFF2DE), Color(0xFFF8EDC4), Color(0xFF1D2027), Color(0xFF4A4F5A)),
            "oscuro" to SobrioColores(Color(0xFF111212), Color(0xFF19191A), Color(0xFF232425), Color(0xFFEBEBEC), Color(0xFFAAABAC), Color(0xFF303031), Color(0xFFADB1B8), Color(0xFF111213), Color(0xFF2F3032), Color(0xFF82878C), Color(0xFF342E15), Color(0xFF7CC49A), Color(0xFFEF8C72), Color(0xFF070708), Color(0xFFECEEF2), Color(0xFF252C35), Color(0xFF2F2739), Color(0xFF1B3125), Color(0xFF342E15), Color(0xFFEBEBEC), Color(0xFFAAABAC)),
            "negro" to SobrioColores(Color(0xFF000000), Color(0xFF090909), Color(0xFF131414), Color(0xFFEBEBEC), Color(0xFFAAABAC), Color(0xFF212222), Color(0xFFADB1B8), Color(0xFF111213), Color(0xFF1E1F21), Color(0xFF82878C), Color(0xFF231D05), Color(0xFF7CC49A), Color(0xFFEF8C72), Color(0xFF000000), Color(0xFFECEEF2), Color(0xFF141B24), Color(0xFF1E1628), Color(0xFF0A2015), Color(0xFF231D05), Color(0xFFEBEBEC), Color(0xFFAAABAC)),
        ),
        "azul" to mapOf(
            "claro" to SobrioColores(Color(0xFFEDF4FD), Color(0xFFFFFFFF), Color(0xFFE0EBF8), Color(0xFF161B22), Color(0xFF5C646E), Color(0xFFDFE3EA), Color(0xFF3F70AD), Color(0xFFFFFFFF), Color(0xFFD7E8FE), Color(0xFF91BAEF), Color(0xFFF8EDC4), Color(0xFF2F7A4B), Color(0xFFB4412C), Color(0xFF12161B), Color(0xFFF4F5F7), Color(0xFFD4E6FF), Color(0xFFEBDEFB), Color(0xFFCFF2DE), Color(0xFFF8EDC4), Color(0xFF1D2027), Color(0xFF4A4F5A)),
            "oscuro" to SobrioColores(Color(0xFF0E1217), Color(0xFF161A1E), Color(0xFF20242B), Color(0xFFE8EBF1), Color(0xFFA5ABB4), Color(0xFF2C3136), Color(0xFF89B4EC), Color(0xFF0C121A), Color(0xFF223144), Color(0xFF6188BB), Color(0xFF342E15), Color(0xFF7CC49A), Color(0xFFEF8C72), Color(0xFF05070B), Color(0xFFECEEF2), Color(0xFF1E2C3F), Color(0xFF2F2739), Color(0xFF1B3125), Color(0xFF342E15), Color(0xFFE8EBF1), Color(0xFFA5ABB4)),
            "negro" to SobrioColores(Color(0xFF000000), Color(0xFF07090D), Color(0xFF10141A), Color(0xFFE8EBF1), Color(0xFFA5ABB4), Color(0xFF1E2227), Color(0xFF89B4EC), Color(0xFF0C121A), Color(0xFF122032), Color(0xFF6188BB), Color(0xFF231D05), Color(0xFF7CC49A), Color(0xFFEF8C72), Color(0xFF000000), Color(0xFFECEEF2), Color(0xFF0D1B2D), Color(0xFF1E1628), Color(0xFF0A2015), Color(0xFF231D05), Color(0xFFE8EBF1), Color(0xFFA5ABB4)),
        ),
        "turquesa" to mapOf(
            "claro" to SobrioColores(Color(0xFFEDF5F6), Color(0xFFFFFFFF), Color(0xFFDFEDED), Color(0xFF151C1C), Color(0xFF5C6566), Color(0xFFDEE4E5), Color(0xFF2A797D), Color(0xFFFFFFFF), Color(0xFFD0EDEE), Color(0xFF89C4C6), Color(0xFFF8EDC4), Color(0xFF2F7A4B), Color(0xFFB4412C), Color(0xFF121717), Color(0xFFF4F5F7), Color(0xFFCEEBED), Color(0xFFEBDEFB), Color(0xFFCFF2DE), Color(0xFFF8EDC4), Color(0xFF1D2027), Color(0xFF4A4F5A)),
            "oscuro" to SobrioColores(Color(0xFF0D1313), Color(0xFF161A1B), Color(0xFF1F2526), Color(0xFFE7ECEC), Color(0xFFA4ADAD), Color(0xFF2C3232), Color(0xFF80BEC1), Color(0xFF0A1314), Color(0xFF1F3536), Color(0xFF589194), Color(0xFF342E15), Color(0xFF7CC49A), Color(0xFFEF8C72), Color(0xFF050808), Color(0xFFECEEF2), Color(0xFF1A3031), Color(0xFF2F2739), Color(0xFF1B3125), Color(0xFF342E15), Color(0xFFE7ECEC), Color(0xFFA4ADAD)),
            "negro" to SobrioColores(Color(0xFF000000), Color(0xFF060A0A), Color(0xFF0F1515), Color(0xFFE7ECEC), Color(0xFFA4ADAD), Color(0xFF1D2323), Color(0xFF80BEC1), Color(0xFF0A1314), Color(0xFF0E2324), Color(0xFF589194), Color(0xFF231D05), Color(0xFF7CC49A), Color(0xFFEF8C72), Color(0xFF000000), Color(0xFFECEEF2), Color(0xFF091E20), Color(0xFF1E1628), Color(0xFF0A2015), Color(0xFF231D05), Color(0xFFE7ECEC), Color(0xFFA4ADAD)),
        ),
        "verde" to mapOf(
            "claro" to SobrioColores(Color(0xFFEFF6F0), Color(0xFFFFFFFF), Color(0xFFE2EDE4), Color(0xFF171C18), Color(0xFF5E665F), Color(0xFFDFE4E0), Color(0xFF457A51), Color(0xFFFFFFFF), Color(0xFFD7EDDA), Color(0xFF99C4A1), Color(0xFFF8EDC4), Color(0xFF2F7A4B), Color(0xFFB4412C), Color(0xFF131714), Color(0xFFF4F5F7), Color(0xFFD5ECD9), Color(0xFFEBDEFB), Color(0xFFCFF2DE), Color(0xFFF8EDC4), Color(0xFF1D2027), Color(0xFF4A4F5A)),
            "oscuro" to SobrioColores(Color(0xFF0F130F), Color(0xFF171A18), Color(0xFF202621), Color(0xFFE8ECE9), Color(0xFFA6ADA7), Color(0xFF2D322E), Color(0xFF91BF99), Color(0xFF0D140E), Color(0xFF253528), Color(0xFF689271), Color(0xFF342E15), Color(0xFF7CC49A), Color(0xFFEF8C72), Color(0xFF060806), Color(0xFFECEEF2), Color(0xFF203023), Color(0xFF2F2739), Color(0xFF1B3125), Color(0xFF342E15), Color(0xFFE8ECE9), Color(0xFFA6ADA7)),
            "negro" to SobrioColores(Color(0xFF000000), Color(0xFF070A08), Color(0xFF101511), Color(0xFFE8ECE9), Color(0xFFA6ADA7), Color(0xFF1F231F), Color(0xFF91BF99), Color(0xFF0D140E), Color(0xFF142317), Color(0xFF689271), Color(0xFF231D05), Color(0xFF7CC49A), Color(0xFFEF8C72), Color(0xFF000000), Color(0xFFECEEF2), Color(0xFF101F13), Color(0xFF1E1628), Color(0xFF0A2015), Color(0xFF231D05), Color(0xFFE8ECE9), Color(0xFFA6ADA7)),
        ),
        "amarillo" to mapOf(
            "claro" to SobrioColores(Color(0xFFF6F4E9), Color(0xFFFFFFFF), Color(0xFFEDEADA), Color(0xFF1C1B13), Color(0xFF666458), Color(0xFFE4E3DC), Color(0xFF806E05), Color(0xFFFFFFFF), Color(0xFFEEE7C5), Color(0xFFC6B876), Color(0xFFF8EDC4), Color(0xFF2F7A4B), Color(0xFFB4412C), Color(0xFF171610), Color(0xFFF4F5F7), Color(0xFFECE6C4), Color(0xFFEBDEFB), Color(0xFFCFF2DE), Color(0xFFF8EDC4), Color(0xFF1D2027), Color(0xFF4A4F5A)),
            "oscuro" to SobrioColores(Color(0xFF13120C), Color(0xFF1B1A14), Color(0xFF26241C), Color(0xFFECEBE5), Color(0xFFADABA1), Color(0xFF32302A), Color(0xFFC1B26B), Color(0xFF141207), Color(0xFF363118), Color(0xFF948745), Color(0xFF342E15), Color(0xFF7CC49A), Color(0xFFEF8C72), Color(0xFF080704), Color(0xFFECEEF2), Color(0xFF312C13), Color(0xFF2F2739), Color(0xFF1B3125), Color(0xFF342E15), Color(0xFFECEBE5), Color(0xFFADABA1)),
            "negro" to SobrioColores(Color(0xFF000000), Color(0xFF0A0905), Color(0xFF15140D), Color(0xFFECEBE5), Color(0xFFADABA1), Color(0xFF23221B), Color(0xFFC1B26B), Color(0xFF141207), Color(0xFF241F07), Color(0xFF948745), Color(0xFF231D05), Color(0xFF7CC49A), Color(0xFFEF8C72), Color(0xFF000000), Color(0xFFECEEF2), Color(0xFF201B03), Color(0xFF1E1628), Color(0xFF0A2015), Color(0xFF231D05), Color(0xFFECEBE5), Color(0xFFADABA1)),
        ),
        "naranja" to mapOf(
            "claro" to SobrioColores(Color(0xFFFCF1EA), Color(0xFFFFFFFF), Color(0xFFF7E6DB), Color(0xFF211913), Color(0xFF6D6159), Color(0xFFE9E1DC), Color(0xFFA65C20), Color(0xFFFFFFFF), Color(0xFFFEDFCC), Color(0xFFE8A77B), Color(0xFFF8EDC4), Color(0xFF2F7A4B), Color(0xFFB4412C), Color(0xFF1B1510), Color(0xFFF4F5F7), Color(0xFFFEDDC7), Color(0xFFEBDEFB), Color(0xFFCFF2DE), Color(0xFFF8EDC4), Color(0xFF1D2027), Color(0xFF4A4F5A)),
            "oscuro" to SobrioColores(Color(0xFF16100C), Color(0xFF1E1815), Color(0xFF2A221D), Color(0xFFF0EAE6), Color(0xFFB3A8A1), Color(0xFF362F2A), Color(0xFFE4A071), Color(0xFF190F08), Color(0xFF412A1A), Color(0xFFB3764B), Color(0xFF342E15), Color(0xFF7CC49A), Color(0xFFEF8C72), Color(0xFF0B0604), Color(0xFFECEEF2), Color(0xFF3C2515), Color(0xFF2F2739), Color(0xFF1B3125), Color(0xFF342E15), Color(0xFFF0EAE6), Color(0xFFB3A8A1)),
            "negro" to SobrioColores(Color(0xFF000000), Color(0xFF0D0806), Color(0xFF19120D), Color(0xFFF0EAE6), Color(0xFFB3A8A1), Color(0xFF27201C), Color(0xFFE4A071), Color(0xFF190F08), Color(0xFF2F1909), Color(0xFFB3764B), Color(0xFF231D05), Color(0xFF7CC49A), Color(0xFFEF8C72), Color(0xFF000000), Color(0xFFECEEF2), Color(0xFF2A1405), Color(0xFF1E1628), Color(0xFF0A2015), Color(0xFF231D05), Color(0xFFF0EAE6), Color(0xFFB3A8A1)),
        ),
        "rojo" to mapOf(
            "claro" to SobrioColores(Color(0xFFFEF0EF), Color(0xFFFFFFFF), Color(0xFFF9E4E2), Color(0xFF221817), Color(0xFF6E5F5E), Color(0xFFEAE0E0), Color(0xFFAD5151), Color(0xFFFFFFFF), Color(0xFFFEDDDB), Color(0xFFEF9F9C), Color(0xFFF8EDC4), Color(0xFF2F7A4B), Color(0xFFB4412C), Color(0xFF1C1413), Color(0xFFF4F5F7), Color(0xFFFEDBD9), Color(0xFFEBDEFB), Color(0xFFCFF2DE), Color(0xFFF8EDC4), Color(0xFF1D2027), Color(0xFF4A4F5A)),
            "oscuro" to SobrioColores(Color(0xFF170F0F), Color(0xFF1E1817), Color(0xFF2B2121), Color(0xFFF1E9E8), Color(0xFFB5A7A6), Color(0xFF372E2D), Color(0xFFEB9794), Color(0xFF1A0E0D), Color(0xFF442726), Color(0xFFB96E6C), Color(0xFF342E15), Color(0xFF7CC49A), Color(0xFFEF8C72), Color(0xFF0B0606), Color(0xFFECEEF2), Color(0xFF3E2221), Color(0xFF2F2739), Color(0xFF1B3125), Color(0xFF342E15), Color(0xFFF1E9E8), Color(0xFFB5A7A6)),
            "negro" to SobrioColores(Color(0xFF000000), Color(0xFF0D0807), Color(0xFF1A1111), Color(0xFFF1E9E8), Color(0xFFB5A7A6), Color(0xFF281F1F), Color(0xFFEB9794), Color(0xFF1A0E0D), Color(0xFF311616), Color(0xFFB96E6C), Color(0xFF231D05), Color(0xFF7CC49A), Color(0xFFEF8C72), Color(0xFF000000), Color(0xFFECEEF2), Color(0xFF2C1211), Color(0xFF1E1628), Color(0xFF0A2015), Color(0xFF231D05), Color(0xFFF1E9E8), Color(0xFFB5A7A6)),
        ),
        "rosa" to mapOf(
            "claro" to SobrioColores(Color(0xFFFBF0F4), Color(0xFFFFFFFF), Color(0xFFF5E4EA), Color(0xFF20181B), Color(0xFF6B6064), Color(0xFFE8E0E3), Color(0xFF9F5774), Color(0xFFFFFFFF), Color(0xFFFEDCE7), Color(0xFFE1A2BA), Color(0xFFF8EDC4), Color(0xFF2F7A4B), Color(0xFFB4412C), Color(0xFF1A1416), Color(0xFFF4F5F7), Color(0xFFFCDAE6), Color(0xFFEBDEFB), Color(0xFFCFF2DE), Color(0xFFF8EDC4), Color(0xFF1D2027), Color(0xFF4A4F5A)),
            "oscuro" to SobrioColores(Color(0xFF161012), Color(0xFF1D181A), Color(0xFF292224), Color(0xFFEFE9EB), Color(0xFFB2A7AB), Color(0xFF352E30), Color(0xFFDD9BB4), Color(0xFF180E12), Color(0xFF3F2931), Color(0xFFAD7289), Color(0xFF342E15), Color(0xFF7CC49A), Color(0xFFEF8C72), Color(0xFF0A0607), Color(0xFFECEEF2), Color(0xFF3A242C), Color(0xFF2F2739), Color(0xFF1B3125), Color(0xFF342E15), Color(0xFFEFE9EB), Color(0xFFB2A7AB)),
            "negro" to SobrioColores(Color(0xFF000000), Color(0xFF0C0809), Color(0xFF191114), Color(0xFFEFE9EB), Color(0xFFB2A7AB), Color(0xFF262022), Color(0xFFDD9BB4), Color(0xFF180E12), Color(0xFF2D1820), Color(0xFFAD7289), Color(0xFF231D05), Color(0xFF7CC49A), Color(0xFFEF8C72), Color(0xFF000000), Color(0xFFECEEF2), Color(0xFF28131B), Color(0xFF1E1628), Color(0xFF0A2015), Color(0xFF231D05), Color(0xFFEFE9EB), Color(0xFFB2A7AB)),
        ),
        "morado" to mapOf(
            "claro" to SobrioColores(Color(0xFFF5F2FC), Color(0xFFFFFFFF), Color(0xFFEBE7F6), Color(0xFF1C1921), Color(0xFF65616C), Color(0xFFE4E1E9), Color(0xFF7C61A8), Color(0xFFFFFFFF), Color(0xFFEAE1FE), Color(0xFFC0ABE8), Color(0xFFF8EDC4), Color(0xFF2F7A4B), Color(0xFFB4412C), Color(0xFF17151B), Color(0xFFF4F5F7), Color(0xFFE9DEFF), Color(0xFFEBDEFB), Color(0xFFCFF2DE), Color(0xFFF8EDC4), Color(0xFF1D2027), Color(0xFF4A4F5A)),
            "oscuro" to SobrioColores(Color(0xFF121016), Color(0xFF1A181D), Color(0xFF25232A), Color(0xFFECEAF0), Color(0xFFACA9B3), Color(0xFF312F36), Color(0xFFBAA4E4), Color(0xFF131019), Color(0xFF332C42), Color(0xFF8E7AB4), Color(0xFF342E15), Color(0xFF7CC49A), Color(0xFFEF8C72), Color(0xFF08070B), Color(0xFFECEEF2), Color(0xFF2E273C), Color(0xFF2F2739), Color(0xFF1B3125), Color(0xFF342E15), Color(0xFFECEAF0), Color(0xFFACA9B3)),
            "negro" to SobrioColores(Color(0xFF000000), Color(0xFF0A080D), Color(0xFF151219), Color(0xFFECEAF0), Color(0xFFACA9B3), Color(0xFF222027), Color(0xFFBAA4E4), Color(0xFF131019), Color(0xFF221B2F), Color(0xFF8E7AB4), Color(0xFF231D05), Color(0xFF7CC49A), Color(0xFFEF8C72), Color(0xFF000000), Color(0xFFECEEF2), Color(0xFF1D162A), Color(0xFF1E1628), Color(0xFF0A2015), Color(0xFF231D05), Color(0xFFECEAF0), Color(0xFFACA9B3)),
        ),
        "cafe" to mapOf(
            "claro" to SobrioColores(Color(0xFFF7F2EF), Color(0xFFFFFFFF), Color(0xFFEFE8E3), Color(0xFF1D1A17), Color(0xFF67625F), Color(0xFFE5E2E0), Color(0xFF856851), Color(0xFFFFFFFF), Color(0xFFF1E3D9), Color(0xFFCBB29E), Color(0xFFF8EDC4), Color(0xFF2F7A4B), Color(0xFFB4412C), Color(0xFF181514), Color(0xFFF4F5F7), Color(0xFFF0E1D6), Color(0xFFEBDEFB), Color(0xFFCFF2DE), Color(0xFFF8EDC4), Color(0xFF1D2027), Color(0xFF4A4F5A)),
            "oscuro" to SobrioColores(Color(0xFF13110F), Color(0xFF1B1917), Color(0xFF262321), Color(0xFFEDEBE9), Color(0xFFAEAAA7), Color(0xFF32302E), Color(0xFFC6AB97), Color(0xFF15110E), Color(0xFF372E27), Color(0xFF99816E), Color(0xFF342E15), Color(0xFF7CC49A), Color(0xFFEF8C72), Color(0xFF090706), Color(0xFFECEEF2), Color(0xFF332921), Color(0xFF2F2739), Color(0xFF1B3125), Color(0xFF342E15), Color(0xFFEDEBE9), Color(0xFFAEAAA7)),
            "negro" to SobrioColores(Color(0xFF000000), Color(0xFF0B0907), Color(0xFF161311), Color(0xFFEDEBE9), Color(0xFFAEAAA7), Color(0xFF24211F), Color(0xFFC6AB97), Color(0xFF15110E), Color(0xFF261D17), Color(0xFF99816E), Color(0xFF231D05), Color(0xFF7CC49A), Color(0xFFEF8C72), Color(0xFF000000), Color(0xFFECEEF2), Color(0xFF221811), Color(0xFF1E1628), Color(0xFF0A2015), Color(0xFF231D05), Color(0xFFEDEBE9), Color(0xFFAEAAA7)),
        ),
        "lila" to mapOf(
            "claro" to SobrioColores(Color(0xFFF5F2F9), Color(0xFFFFFFFF), Color(0xFFECE7F2), Color(0xFF1C191E), Color(0xFF656269), Color(0xFFE4E2E7), Color(0xFF7C6695), Color(0xFFFFFFFF), Color(0xFFEBE2F7), Color(0xFFC0AED7), Color(0xFFF8EDC4), Color(0xFF2F7A4B), Color(0xFFB4412C), Color(0xFF171519), Color(0xFFF4F5F7), Color(0xFFE9E0F6), Color(0xFFEBDEFB), Color(0xFFCFF2DE), Color(0xFFF8EDC4), Color(0xFF1D2027), Color(0xFF4A4F5A)),
            "oscuro" to SobrioColores(Color(0xFF121115), Color(0xFF1A191C), Color(0xFF252328), Color(0xFFECEAEE), Color(0xFFACA9B0), Color(0xFF312F34), Color(0xFFBAA7D2), Color(0xFF131017), Color(0xFF332D3C), Color(0xFF8E7DA4), Color(0xFF342E15), Color(0xFF7CC49A), Color(0xFFEF8C72), Color(0xFF080709), Color(0xFFECEEF2), Color(0xFF2E2836), Color(0xFF2F2739), Color(0xFF1B3125), Color(0xFF342E15), Color(0xFFECEAEE), Color(0xFFACA9B0)),
            "negro" to SobrioColores(Color(0xFF000000), Color(0xFF0A080B), Color(0xFF151317), Color(0xFFECEAEE), Color(0xFFACA9B0), Color(0xFF222125), Color(0xFFBAA7D2), Color(0xFF131017), Color(0xFF221C2A), Color(0xFF8E7DA4), Color(0xFF231D05), Color(0xFF7CC49A), Color(0xFFEF8C72), Color(0xFF000000), Color(0xFFECEEF2), Color(0xFF1D1725), Color(0xFF1E1628), Color(0xFF0A2015), Color(0xFF231D05), Color(0xFFECEAEE), Color(0xFFACA9B0)),
        ),
        "dorado" to mapOf(
            "claro" to SobrioColores(Color(0xFFF7F3EB), Color(0xFFFFFFFF), Color(0xFFEFE9DD), Color(0xFF1D1A15), Color(0xFF67635A), Color(0xFFE5E3DD), Color(0xFF856B2F), Color(0xFFFFFFFF), Color(0xFFF1E5CD), Color(0xFFCBB585), Color(0xFFF8EDC4), Color(0xFF2F7A4B), Color(0xFFB4412C), Color(0xFF181611), Color(0xFFF4F5F7), Color(0xFFEFE3CB), Color(0xFFEBDEFB), Color(0xFFCFF2DE), Color(0xFFF8EDC4), Color(0xFF1D2027), Color(0xFF4A4F5A)),
            "oscuro" to SobrioColores(Color(0xFF13110D), Color(0xFF1B1915), Color(0xFF26241E), Color(0xFFEDEBE7), Color(0xFFAEAAA3), Color(0xFF32302B), Color(0xFFC6AE7C), Color(0xFF15110A), Color(0xFF382F1E), Color(0xFF998356), Color(0xFF342E15), Color(0xFF7CC49A), Color(0xFFEF8C72), Color(0xFF090705), Color(0xFFECEEF2), Color(0xFF322A19), Color(0xFF2F2739), Color(0xFF1B3125), Color(0xFF342E15), Color(0xFFEDEBE7), Color(0xFFAEAAA3)),
            "negro" to SobrioColores(Color(0xFF000000), Color(0xFF0B0906), Color(0xFF16130E), Color(0xFFEDEBE7), Color(0xFFAEAAA3), Color(0xFF24211D), Color(0xFFC6AE7C), Color(0xFF15110A), Color(0xFF261E0D), Color(0xFF998356), Color(0xFF231D05), Color(0xFF7CC49A), Color(0xFFEF8C72), Color(0xFF000000), Color(0xFFECEEF2), Color(0xFF211909), Color(0xFF1E1628), Color(0xFF0A2015), Color(0xFF231D05), Color(0xFFEDEBE7), Color(0xFFAEAAA3)),
        ),
    )

    /** Colores de un tono y modo ("claro", "oscuro" o "negro"); si no existen, Azul y Claro. */
    fun colores(tono: String = TONO_POR_DEFECTO, modo: String = "claro"): SobrioColores {
        val t = tonos[tono] ?: tonos.getValue(TONO_POR_DEFECTO)
        return t[modo] ?: t.getValue("claro")
    }
}
