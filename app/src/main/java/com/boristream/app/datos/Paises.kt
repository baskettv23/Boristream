package com.boristream.app.datos

/** País de un canal o categoría según su prefijo: "PR | Wapa", "MX: Las Estrellas". */
object Paises {
    val nombres = linkedMapOf(
        "PR" to "Puerto Rico", "US" to "Estados Unidos", "MX" to "México", "ES" to "España", "DO" to "Rep. Dominicana", "CO" to "Colombia", "AR" to "Argentina", "PE" to "Perú",
        "CL" to "Chile", "VE" to "Venezuela", "EC" to "Ecuador", "CU" to "Cuba", "GT" to "Guatemala", "HN" to "Honduras", "SV" to "El Salvador", "NI" to "Nicaragua", "CR" to "Costa Rica", "PA" to "Panamá",
        "BO" to "Bolivia", "PY" to "Paraguay", "UY" to "Uruguay", "BR" to "Brasil", "CA" to "Canadá", "UK" to "Reino Unido", "FR" to "Francia", "IT" to "Italia", "DE" to "Alemania", "PT" to "Portugal",
    )
    private val otros = mapOf("USA" to "US", "GB" to "UK", "RD" to "DO", "MEX" to "MX", "ESP" to "ES", "ARG" to "AR", "COL" to "CO", "PER" to "PE", "CHI" to "CL", "VEN" to "VE")
    private val prefijo = Regex("""^[^\p{L}\p{N}]*([A-Za-z]{2,3})\s*(?:[|:┃]|\s-\s)""")

    fun codigo(nombre: String): String = prefijo.find(nombre)?.groupValues?.get(1)?.uppercase()?.let { otros[it] ?: it }?.takeIf { it in nombres }.orEmpty()
}
