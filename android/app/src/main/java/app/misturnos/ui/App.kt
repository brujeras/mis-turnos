package app.misturnos.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.selection.selectable
import androidx.core.view.WindowCompat
import app.misturnos.*
import app.misturnos.core.Kind
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(ctl: Controller, pickPdf: () -> Unit) {
    LaunchedEffect(Unit) { while (true) { delay(30_000); ctl.tick() } }
    val home = ctl.screen == Screen.TABS && ctl.state.ready
    BackHandler(ctl.screen != Screen.TABS || home && (ctl.tab != Tab.TODAY || ctl.year != null)) { if (ctl.screen != Screen.TABS) ctl.cancel() else if (ctl.year != null) ctl.year = null else ctl.open(Tab.TODAY) }

    // la barra de estado se lee sobre el color de cada pantalla
    val hero = heroKind(ctl)
    val lightBar = when { ctl.screen != Screen.TABS -> !C.dark; !home -> true; ctl.tab == Tab.TODAY && hero != null -> hero != Kind.CLOSE; else -> !C.dark }
    LocalActivity.current?.window?.let { w -> SideEffect { WindowCompat.getInsetsController(w, w.decorView).isAppearanceLightStatusBars = lightBar } }

    Box(Modifier.fillMaxSize().background(C.bg), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 600.dp).fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                when {
                    ctl.screen == Screen.WHO -> WhoScreen(ctl)
                    ctl.screen == Screen.REVIEW -> ReviewScreen(ctl)
                    !home -> WelcomeScreen(ctl, pickPdf)
                    else -> AnimatedContent(ctl.tab to ctl.yearly, transitionSpec = {
                        // el año se abre alejándose del mes y se cierra acercándose
                        if (initialState.second == targetState.second) fadeIn() togetherWith fadeOut()
                        else if (targetState.second) fadeIn() + scaleIn(initialScale = 1.12f) togetherWith fadeOut() + scaleOut(targetScale = .85f)
                        else fadeIn() + scaleIn(initialScale = .85f) togetherWith fadeOut() + scaleOut(targetScale = 1.12f)
                    }, label = "vista") { (tab, year) ->
                        if (year) YearScreen(ctl) else when (tab) { Tab.TODAY -> TodayScreen(ctl); Tab.MONTH -> MonthScreen(ctl); Tab.FAIR -> FairScreen(ctl); Tab.PAY -> PayScreen(ctl, pickPdf) }
                    }
                }
                Toast(ctl, Modifier.align(Alignment.BottomCenter))
            }
            if (home) NavBar(ctl)
        }
    }
    ctl.sheet?.let { s ->
        ModalBottomSheet({ if (s == Sheet.Pair) ctl.sync?.closePair(); ctl.sheet = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
            SheetBody(s, ctl, pickPdf)
        }
    }
}

@Composable
fun SheetBody(s: Sheet, ctl: Controller, pickPdf: () -> Unit) = CompositionLocalProvider(LocalContentColor provides C.ink) {
    Column(Modifier.verticalScroll(rememberScrollState()).imePadding().padding(start = 20.dp, end = 20.dp, bottom = 24.dp), Arrangement.spacedBy(12.dp)) {
        val pdf = { ctl.sheet = null; pickPdf() }
        when (s) {
            is Sheet.DayInfo -> DaySheet(ctl, s.d)
            is Sheet.Edit -> key(s) { EditSheet(ctl, s.d) }
            is Sheet.PayForm -> key(s) { PaySheet(ctl, s.ym, s.slip) }
            is Sheet.Dates -> key(s) { DatesSheet(ctl, s.ym) }
            Sheet.Plus -> PlusSheet(ctl, pdf)
            Sheet.Settings -> SettingsSheet(ctl, pdf)
            Sheet.Name -> NameSheet(ctl)
            Sheet.Pair -> PairSheet(ctl)
            Sheet.Join -> JoinSheet(ctl)
            Sheet.FairFilter -> FairFilterSheet(ctl)
            is Sheet.FairList -> FairListSheet(ctl, s.m)
            is Sheet.Versus -> VersusSheet(ctl, s.name)
            is Sheet.Device -> DeviceSheet(ctl, s)
        }
        // los avisos de abajo quedan tapados por la hoja
        if (s == Sheet.Settings || s == Sheet.Pair || s == Sheet.Join || s is Sheet.Device) ctl.notice?.takeIf { it.undo == null }?.let { Note(it.text) }
    }
}

@Composable
private fun NavBar(ctl: Controller) = Column {
    Line()
    Row(Modifier.navigationBarsPadding().padding(12.dp, 8.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        for ((t, i) in listOf(Tab.TODAY to Icons.today, Tab.MONTH to Icons.month, Tab.FAIR to Icons.fair, Tab.PAY to Icons.pay).filter { it.first in ctl.tabs }) {
            val on = ctl.tab == t
            CompositionLocalProvider(LocalContentColor provides if (on) C.ink else C.mute) {
                Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (on) C.soft else C.bg).selectable(on, role = Role.Tab) { ctl.open(t) }.heightIn(min = 56.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                    Ico(i, null); T(if (t == Tab.MONTH && !ctl.can.month) "Año" else t.label, size = fit(13f, 1.1f), w = if (on) W8 else W6, maxLines = 1)
                }
            }
        }
        if (!ctl.viewer) Box(Modifier.size(58.dp, 56.dp).press(16.dp) { ctl.sheet = Sheet.Plus }.background(C.ink), Alignment.Center) {
            CompositionLocalProvider(LocalContentColor provides C.bg) { Ico(Icons.add, "Añadir turnos") }
        }
    }
}

@Composable
private fun Toast(ctl: Controller, m: Modifier) {
    val n = ctl.notice
    LaunchedEffect(n) { if (n != null) { delay(6000); ctl.notice = null } }
    val text = if (ctl.reading) "Leyendo el PDF…" else n?.text ?: return
    Row(m.navigationBarsPadding().padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.ink).heightIn(min = 56.dp).padding(start = 16.dp, end = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
        Arrangement.SpaceBetween, Alignment.CenterVertically) {
        CompositionLocalProvider(LocalContentColor provides C.bg) {
            T(text, Modifier.weight(1f).padding(vertical = 8.dp), w = W6)
            if (!ctl.reading && n?.undo != null) Link("Deshacer") { ctl.undo(n) }
        }
    }
}
