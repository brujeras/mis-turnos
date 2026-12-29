package app.misturnos.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Qué deja ver el dueño en cada móvil. Hoy se ve siempre. */
@Serializable data class Perms(val month: Boolean = true, val year: Boolean = false, val pay: Boolean = false, val fair: Boolean = false)
/** Cada móvil emparejado tiene su propia copia en la nube, solo con lo que se le permite. */
@Serializable data class Share(val space: String, val can: Perms = Perms())
/** Con qué está emparejado este móvil: como lector de [space] o como dueño de [shares]. */
@Serializable data class Link(val space: String = "", val owner: Boolean, val pay: Boolean = false, val shares: List<Share> = emptyList()) {
    /** Hasta la 0.3 había una sola copia para todos y un permiso, [pay]. */
    val all get() = shares.ifEmpty { if (owner && space.isNotEmpty()) listOf(Share(space, Perms(year = pay, pay = pay))) else emptyList() }
}
/** Lo único que sale del móvil. Los que falten vienen de una versión que no los tenía. */
@Serializable data class Shared(val state: State, val pay: Boolean, val month: Boolean = true, val year: Boolean = true, val fair: Fairness? = null) {
    val can get() = Perms(month, year, pay, fair != null)
}
data class Member(val id: String, val name: String)
class Device(val share: Share, val who: Member)

val json = Json { ignoreUnknownKeys = true }

/** Deja solo a la persona elegida y lo permitido: el resumen del año lleva horas pero no euros, y sin él ni la nómina no va ninguna de las dos cosas. */
fun State.toShare(can: Perms): Shared {
    val name = me
    val own = weeks.mapValues { (_, v) -> v.mapNotNull { w -> w.people[name]?.let { w.copy(people = mapOf(name!! to it)) } } }.filterValues { it.isNotEmpty() }
    val p = mine.let { when {
        can.pay -> it
        can.year -> Person(it.edits, it.picks, it.real, pay = it.pay.mapValues { (_, c) -> Pay(week = c.week, s1 = c.s1, s2 = c.s2, e = c.e) })
        else -> Person(it.edits, it.picks)
    } }
    return Shared(State(name, name, own, if (name == null) emptyMap() else mapOf(name to p)), can.pay, can.month, can.year, if (can.fair) Fair(this).result ?: Fairness(0, false, emptyList()) else null)
}

/** Contenido del QR y del enlace: espacio y código de un solo uso. */
data class Invite(val space: String, val code: String) {
    override fun toString() = "misturnos:$space:$code"
    companion object {
        private val RE = Regex("misturnos:([A-Za-z0-9]{10,40}):([A-Za-z0-9]{20,40})")
        fun parse(s: String) = RE.find(s)?.let { Invite(it.groupValues[1], it.groupValues[2]) }
    }
}
