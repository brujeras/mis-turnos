package app.misturnos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.misturnos.*
import app.misturnos.core.*
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

@Composable
fun WelcomeScreen(ctl: Controller, pick: () -> Unit) = if (ctl.viewer) WaitingScreen(ctl) else Toned(Tone(Yellow, Ink), 0.dp, Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).safeDrawingPadding().padding(20.dp), Arrangement.spacedBy(12.dp)) {
        H1("Tus turnos, de un vistazo", size = 48.sp)
        BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 34.dp)) {
            val w = maxWidth
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for ((x, l, c) in listOf(Triple(0f, .46f, Color.White), Triple(.26f, .52f, Coral), Triple(.52f, .48f, Violet), Triple(0f, 1f, Ice)))
                    Box(Modifier.padding(start = w * x).width(w * l).height(32.dp).clip(RoundedCornerShape(16.dp)).background(c))
            }
        }
        T("Añade el PDF de la semana y busca tu nombre, o pon los turnos a mano.", size = 18.sp, w = W6)
        Big("Elegir PDF", bg = Ink, on = Color.White, f = pick)
        Big("Ponerlos a mano", bg = Color.White.copy(alpha = .55f), on = Ink) { ctl.sheet = Sheet.Name }
        Link("Probar con un ejemplo", Modifier.fillMaxWidth(), ctl::example)
        if (ctl.sync?.available == true) Link("Ver los turnos de otro móvil", Modifier.fillMaxWidth()) { ctl.sheet = Sheet.Join }
        T("También puedes compartir el PDF desde WhatsApp con «Mis turnos». El PDF se lee en el móvil y no se envía a ningún sitio.", size = 14.sp)
    }
}

@Composable
private fun WaitingScreen(ctl: Controller) = Column(Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp), Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
    H1("Esperando los turnos"); T("Este móvil ya está emparejado. Los turnos aparecerán en cuanto haya conexión.")
    Big("Dejar de verlos", alt = true) { ctl.sync?.stop() }
}

@Composable
fun WhoScreen(ctl: Controller) {
    var q by remember { mutableStateOf("") }
    val names = ctl.import?.people ?: (ctl.state.weeks.values.flatten().flatMap { it.people.keys } + listOfNotNull(ctl.state.me, ctl.state.hand)).distinct().sorted()
    val found = names.filter { plain(q.trim()) in plain(it) }
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding().imePadding(), contentPadding = WindowInsets.navigationBars.asPaddingValues()) {
        item {
            Column(Modifier.padding(20.dp, 12.dp, 20.dp, 8.dp), Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) { H1("¿Quién eres?", Modifier.weight(1f)); IconBtn(Icons.close, "Cancelar", ctl::cancel) }
                Mute(if (ctl.import != null && ctl.state.me != null && ctl.state.me !in names) "${nice(ctl.state.me!!)} no aparece en este PDF. Elige tu nombre o cancela." else "Lo recordaremos para los próximos PDF. Puedes cambiarlo en Ajustes.", size = 16.sp)
                Field(q, "Busca tu nombre") { q = it }
            }
        }
        items(found) { n ->
            Column(Modifier.press(0.dp) { ctl.iAm(n) }.padding(horizontal = 20.dp)) {
                T(nice(n) + if (n == ctl.state.me) " (ahora)" else "", Modifier.padding(vertical = 16.dp), w = if (n == ctl.state.me) W9 else W6); Line()
            }
        }
        if (found.isEmpty()) item { Mute("Nadie con ese nombre.", Modifier.padding(20.dp)) }
    }
}

@Composable
fun ReviewScreen(ctl: Controller) {
    val imp = ctl.import ?: return
    val s = ctl.draft
    val b = remember(s) { Book(s) }
    fun changed(w: Week, d: LocalDate, c: Day) = !imp.isOld(s, w) && b.lastPdf(d)?.same(c) == false
    val n = imp.weeks.values.sumOf { w -> w.days.count { d -> w.people[s.me]?.get(d)?.let { changed(w, d, it) } == true } }
    val known = imp.weeks.keys.any { m -> s.weeks[m].orEmpty().any { s.me in it.people } }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp, 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                H1(if (!known) "¿Está todo bien?" else if (n == 0) "Sin cambios" else if (n == 1) "1 día cambia" else "$n días cambian", Modifier.weight(1f)); IconBtn(Icons.close, "Cancelar", ctl::cancel)
            }
            Row(verticalAlignment = Alignment.CenterVertically) { Mute("Turnos de ${nice(s.me!!)}.", Modifier.weight(1f, false), 16.sp); Link("No soy yo", f = ctl::choosePerson) }
            for ((m, w) in imp.weeks) {
                H2("Semana del ${m.f("d 'de' MMMM")}", Modifier.padding(top = 18.dp, bottom = 4.dp))
                val row = w.people[s.me]
                if (row == null) { Mute("No apareces en este PDF.", size = 16.sp); continue }
                if (imp.isOld(s, w)) Note("Este PDF es más antiguo que el que ya tenías. Irá al historial y no cambiará tus turnos.")
                for (d in w.days) {
                    val c = row.getValue(d)
                    Row(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                        DayBox(d, tone(c))
                        Column(Modifier.weight(1f)) {
                            if (changed(w, d, c)) T(b.lastPdf(d)!!.text, color = C.mute, deco = TextDecoration.LineThrough)
                            T(c.text, w = W8)
                            if (c.note.isNotEmpty()) Note("Nota en el PDF: ${c.note}", Modifier.padding(top = 4.dp))
                            if (!imp.isOld(s, w) && imp.clashes(s, d, c)) {
                                Mute("Tú tenías puesto ${b[d]!!.text}", Modifier.padding(vertical = 6.dp))
                                Choices(listOf(false to "Dejar el mío", true to "Usar el PDF"), d in ctl.usePdf) { ctl.usePdf = if (it) ctl.usePdf + d else ctl.usePdf - d }
                            }
                        }
                    }
                    Line()
                }
            }
        }
        Line()
        Big("Guardar mis turnos", Modifier.navigationBarsPadding().padding(20.dp, 12.dp), f = ctl::accept)
    }
}

/** El color de la cabecera de Hoy: el del turno de hoy, también cuando ya ha terminado. */
fun heroKind(ctl: Controller) = ctl.book.todays(ctl.now)?.shift?.kind ?: ctl.book[ctl.today]?.takeIf { it.type == Type.WORK }?.shifts?.last()?.kind

@Composable
fun TodayScreen(ctl: Controller) {
    val b = ctl.book; val today = ctl.today; val x = b.todays(ctl.now); val c = b[today]
    val free = c != null && c.type != Type.NONE && c.type != Type.EMPTY
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Toned(heroKind(ctl)?.let { tone(it) } ?: Tone(if (free) C.free else C.soft, C.ink), 0.dp, Modifier.clip(RoundedCornerShape(bottomStart = 34.dp, bottomEnd = 34.dp)).fillMaxWidth()) {
            Column(Modifier.statusBarsPadding().padding(20.dp, 8.dp, 20.dp, 28.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) { H2((if (ctl.viewer) "Turnos de " else "Hola, ") + nice(ctl.state.me!!).substringBefore(' '), Modifier.weight(1f)); IconBtn(Icons.person, "Ajustes") { ctl.sheet = Sheet.Settings } }
                Spacer(Modifier.height(64.dp))
                T(cap(today.f("EEEE, d 'de' MMMM")), size = 20.sp, w = W8)
                if (x != null) {
                    val on = x.from <= ctl.now; val m = Duration.between(ctl.now, if (on) x.to else x.from).toMinutes()
                    T(clock(if (on) x.shift.end else x.shift.start), size = 96.sp, w = W9, line = 1.05.em, nums = true, maxLines = 1)
                    T(if (on) "Estás trabajando. Sales en ${left(m)}" else "Entras en ${left(m)} y sales a las ${clock(x.shift.end)}", size = 18.sp, w = W6)
                    b[x.date]?.takeIf { it.shifts.size > 1 }?.let { T("Hoy: ${it.text}".takeIf { _ -> x.date == today } ?: it.text, Modifier.padding(top = 4.dp)) }
                } else {
                    H1(if (c?.type == Type.WORK) "Turno terminado" else if (c == null || c.type == Type.EMPTY) "Sin horario" else c.type.label, Modifier.padding(vertical = 8.dp), 46.sp)
                    if (c?.type == Type.WORK) T("Hoy: ${c.text}", size = 18.sp, w = W6)
                    else if (c == null) T(if (ctl.viewer) "Aparecerá aquí cuando lo añadan en el otro móvil." else "Añade el PDF de la semana o ponlo a mano.", size = 18.sp, w = W6)
                }
                // si es de madrugada, el turno en marcha es el de ayer
                val d = x?.date ?: today; val ms = x?.let { b.mates(d, listOf(it.shift)) }.orEmpty()
                val n = short(ms.map { it.name }).map(::nice); val some = if (n.size > 3) n.take(2) + "${n.size - 2} más" else n
                CompositionLocalProvider(LocalContentColor provides Ink) {
                    Row(Modifier.padding(top = 16.dp).fillMaxWidth().press(14.dp) { ctl.openDay(d) }.background(Color.White).heightIn(min = 48.dp).padding(14.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        T(if (some.isEmpty()) "Ver el día" else "Con " + if (some.size == 1) some[0] else some.dropLast(1).joinToString(", ") + " y " + some.last(), Modifier.weight(1f), w = W8); Ico(Icons.next, null)
                    }
                }
            }
        }
        Column(Modifier.padding(20.dp)) {
            b.toConfirm(ctl.now)?.takeIf { !ctl.viewer }?.let { d ->
                Toned(Tone(C.free, C.ink), 20.dp, Modifier.fillMaxWidth().padding(bottom = 22.dp)) {
                    Column(Modifier.padding(16.dp), Arrangement.spacedBy(6.dp)) {
                        H2("¿Hiciste ${hf(b[d]!!.hours)} ${if (d == today) "hoy" else "ayer"}?"); T("El turno era ${b[d]!!.text}.")
                        Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(8.dp)) {
                            Big("Sí, esas", Modifier.weight(1f)) { ctl.update("Horas apuntadas") { it.setReal(d, Math.round(b[d]!!.hours * 60).toInt()) } }
                            Big("Más o menos", Modifier.weight(1f), bg = C.bg, on = C.ink) { ctl.openDay(d) }
                        }
                    }
                }
            }
            H2("Próximos días")
            for (d in (1L..6L).map(today::plusDays)) {
                val c = b[d]?.takeIf { it.type != Type.EMPTY }
                Row(Modifier.fillMaxWidth().press(0.dp) { ctl.openDay(d) }.padding(vertical = 10.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
                    DayBox(d, tone(c))
                    Column(Modifier.weight(1f).padding(start = 4.dp)) {
                        T(c?.text ?: "Sin horario", w = W8, color = if (c == null) C.mute else C.ink)
                        listOfNotNull(c?.takeIf { it.type == Type.WORK }?.let { hf(it.hours) }, "horario cambiado".takeIf { b.versions(d).size > 1 }).takeIf { it.isNotEmpty() }?.let { Mute(it.joinToString(" · ")) }
                    }
                    CompositionLocalProvider(LocalContentColor provides C.mute) { Ico(Icons.next, null) }
                }
                Line()
            }
        }
    }
}

private val EPOCH: LocalDate = LocalDate.of(2020, 1, 6)
/** Páginas que se pasan con el dedo o con las flechas; [page] y [go] las enlazan con la fecha que se mira. */
@Composable
internal fun Pages(page: Int, go: (Int) -> Unit, side: Dp = 20.dp, content: @Composable ColumnScope.(Int, move: (Int) -> Unit) -> Unit) {
    val st = rememberPagerState(page) { 2000 }
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(page)
    LaunchedEffect(page) { if (st.targetPage != page) st.animateScrollToPage(page) }
    LaunchedEffect(st) { snapshotFlow { st.settledPage }.collect { if (it != latest) go(it) } }
    HorizontalPager(st, Modifier.fillMaxSize(), key = { it }) { p ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(side, 12.dp, side, 20.dp)) {
            content(p) { n -> scope.launch { st.animateScrollToPage(p + n) } }
        }
    }
}
@Composable
fun MonthPages(ctl: Controller, side: Dp = 20.dp, content: @Composable ColumnScope.(YearMonth, (Int) -> Unit) -> Unit) {
    val e = YearMonth.from(EPOCH)
    Pages(ChronoUnit.MONTHS.between(e, YearMonth.from(ctl.ref)).toInt(), { ctl.showMonth(e.plusMonths(it.toLong())) }, side) { p, move -> content(e.plusMonths(p.toLong()), move) }
}
@Composable
fun PageHead(title: String, sub: String, move: (Int) -> Unit, label: String = "Ir a hoy", picker: Boolean = false, tap: () -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    IconBtn(Icons.prev, "Anterior") { move(-1) }
    Column(Modifier.weight(1f).press(label = label, f = tap), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) { H1(title, Modifier.weight(1f, false), 26.sp, TextAlign.Center); if (picker) Ico(Icons.down, null, Modifier.padding(start = 2.dp)) }
        T(sub, size = 14.sp, color = C.mute, align = TextAlign.Center)
    }
    IconBtn(Icons.next, "Siguiente") { move(1) }
}

@Composable
fun MonthScreen(ctl: Controller) = MonthPages(ctl, 12.dp) { ym, move ->
    val b = ctl.book; val days = (1..ym.lengthOfMonth()).map(ym::atDay)
    PageHead(ym.title, hf(days.sumOf(b::worked)) + " este mes", move, if (ctl.can.year) "Ver todo el año" else "Ir a hoy", ctl.can.year) { if (ctl.can.year) ctl.year = ym.year else ctl.ref = ctl.today }
    Spacer(Modifier.height(12.dp))
    Row { for (x in "LMXJVSD") T("$x", Modifier.weight(1f).clearAndSetSemantics {}, 13.sp, W6, C.mute, TextAlign.Center) }
    val cells = List(ym.atDay(1).dayOfWeek.value - 1) { null } + days
    for (w in cells.chunked(7)) Row(Modifier.height(IntrinsicSize.Min).padding(top = 4.dp), Arrangement.spacedBy(3.dp)) {
        for (d in w + List(7 - w.size) { null }) if (d == null) Spacer(Modifier.weight(1f)) else MonthCell(Modifier.weight(1f), d, b[d], d == ctl.today) { ctl.openDay(d) }
    }
    val work = days.mapNotNull { b[it] }
    fun n(k: Kind) = work.count { it.type == Type.WORK && it.shifts.last().kind == k }
    Row(Modifier.padding(top = 18.dp), Arrangement.spacedBy(6.dp)) {
        for ((t, v, l) in listOf(Triple(tone(Kind.MORNING), n(Kind.MORNING), "Mañanas"), Triple(tone(Kind.EVENING), n(Kind.EVENING), "Tardes"), Triple(tone(Kind.CLOSE), n(Kind.CLOSE), "Cierres"), Triple(Tone(C.free, C.ink), work.count { it.type in listOf(Type.OFF, Type.VAC, Type.FEST) }, "Libres")))
            Toned(t, 14.dp, Modifier.weight(1f)) { Column(Modifier.padding(9.dp)) { T("$v", size = 26.sp, w = W9, line = 1.1.em); T(l, size = 13.sp, w = W6, maxLines = 1) } }
    }
    Mute("Arriba, la hora de entrada; abajo, la de salida. Si hay dos bloques, es turno partido. Con «?» está sin asignar.", Modifier.padding(top = 14.dp))
}

@Composable
private fun MonthCell(m: Modifier, d: LocalDate, c: Day?, today: Boolean, f: () -> Unit) {
    val work = c?.type == Type.WORK
    val label = "${d.f("d 'de' MMMM")}: ${c?.text ?: "sin horario"}"
    Toned(if (work) Tone(C.soft, C.ink) else tone(c), 13.dp, m.fillMaxHeight().heightIn(min = 66.dp).then(if (today) Modifier.border(2.5.dp, C.ink, RoundedCornerShape(13.dp)) else Modifier).press(13.dp, f = f).semantics { contentDescription = label }) {
        Column(Modifier.fillMaxWidth().padding(2.dp, 6.dp, 2.dp, 3.dp).clearAndSetSemantics {}, Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally) {
            T("${d.dayOfMonth}", w = W8, line = 1.1.em)
            if (work) for (s in c!!.shifts) Toned(tone(s.kind), 11.dp, Modifier.fillMaxWidth(), Alignment.Center) {
                Column(Modifier.padding(vertical = 4.dp)) { for (h in listOf(s.start, s.end)) T(clock(h), size = fit(if (LocalConfiguration.current.screenWidthDp < 350) 11.5f else 12.5f), w = FontWeight7, line = 1.2.em, nums = true, maxLines = 1) }
            } else if (c?.type == Type.NONE) T("?", size = 13.sp, w = W6)
        }
    }
}
private val FontWeight7 = androidx.compose.ui.text.font.FontWeight.Bold
