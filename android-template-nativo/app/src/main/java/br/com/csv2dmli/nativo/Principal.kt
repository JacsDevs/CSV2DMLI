@file:OptIn(ExperimentalFoundationApi::class)

package br.com.csv2dmli.nativo

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

// Tela principal com a mesma estrutura do app HTML no celular (template.html, ≤ 768 px):
// topo na cor primária (marca, busca, colunas/Detalhes/acessibilidade/informações) que some ao
// rolar, conteúdo agrupado por campo semântico ou por letra (Grupos.kt) em cards ou verbetes por
// extenso, o botão de voltar ao topo e a barra de abas Cards · Lista · Salvos · Categorias ·
// Ajustes (Categorias e Ajustes abrem por cima, como a .tela-categorias e o #bottom-sheet-filtros).

enum class Aba { CARDS, LISTA, SALVOS }

/** Estado da tela principal; fica fora dela para sobreviver à ida a uma entrada e à volta. */
class EstadoPrincipal(private val prefs: Preferencias) {
    var aba by mutableStateOf(Aba.CARDS)
    var busca by mutableStateOf("")
    var colunas by mutableIntStateOf(prefs.colunas)
        private set
    var detalhes by mutableStateOf(prefs.detalhes)
        private set
    var ordenarTraducao by mutableStateOf(prefs.ordenarTraducao)
        private set
    var organizarAZ by mutableStateOf(prefs.organizarAZ)
        private set
    var colapsados by mutableStateOf(emptySet<String>())
    val lista = LazyListState()
    // Filtros: campo/subcampo de qualquer nível (Categorias e Ajustes), classe (Ajustes) e letra (A–Z)
    var filtroCampo by mutableStateOf("")
    var filtroClasse by mutableStateOf("")
    var filtroLetra by mutableStateOf("")
    // Janelas por cima da tela principal
    var categoriasAberta by mutableStateOf(false)
    var ajustesAberto by mutableStateOf(false)
    var temaAberto by mutableStateOf(false)
    /** A lista como está na tela, para anterior/próxima na entrada (navegarModal do HTML). */
    var sequencia: List<Entrada> = emptyList()
    // Topo: oculto (rolando para baixo) e compacto (sem a linha da marca, longe do início)
    var oculto by mutableStateOf(false)
    var compacto by mutableStateOf(false)
    var buscaFocada by mutableStateOf(false)
    /** Teclado na tela (medido em CampoBusca). */
    var tecladoAberto by mutableStateOf(false)
    /** Botão de voltar ao topo: aparece ao rolar para cima e some ao rolar para baixo. */
    var mostrarTopo by mutableStateOf(false)
    /** Categoria (caminho sem "Geral") até onde rolar no próximo layout (irParaCategoria). */
    var alvoCategoria by mutableStateOf<String?>(null)
    /** Título e verbete destacados por alguns segundos: (caminho ou chave, marca do toque). */
    var tituloDestacado by mutableStateOf<Pair<String, Long>?>(null)
    var entradaDestacada by mutableStateOf<Pair<String, Long>?>(null)
    /** Posições de onde se saiu por uma relação no modo Lista: o voltar devolve (popstate do HTML). */
    val retornos = mutableStateListOf<Pair<Int, Int>>()

    val temFiltroCategoria: Boolean get() = filtroCampo.isNotEmpty() || (organizarAZ && filtroLetra.isNotEmpty())

    fun mudarColunas(n: Int) { colunas = n; prefs.colunas = n }
    fun alternarDetalhes() { detalhes = !detalhes; prefs.detalhes = detalhes }
    fun alternarOrdenarTraducao() { ordenarTraducao = !ordenarTraducao; prefs.ordenarTraducao = ordenarTraducao }
    fun alternarOrganizarAZ() { organizarAZ = !organizarAZ; prefs.organizarAZ = organizarAZ; filtroLetra = "" }
    fun alternarColapso(caminho: String) {
        colapsados = if (caminho in colapsados) colapsados - caminho else colapsados + caminho
    }
    /** limparFiltroCategoria do HTML: tira o filtro de categoria e o de letra. */
    fun limparFiltroCategoria() { filtroCampo = ""; filtroLetra = "" }
}

/** Resultado de aplicarFiltrosEBusca: a lista na ordem da tela e as letras disponíveis (A–Z). */
private class Resultado(val entradas: List<Entrada>, val letras: List<String>)

@Composable
fun TelaPrincipal(
    dic: Dicionario,
    estado: EstadoPrincipal,
    acoes: AcoesMidia,
    salvos: List<String>,
    alternarSalvo: (String) -> Unit,
    apagarSalvos: () -> Unit,
    navegar: (Tela) -> Unit,
    a11y: Acessibilidade,
) {
    val p = LocalPaleta.current
    val context = LocalContext.current
    val view = LocalView.current
    val escopo = rememberCoroutineScope()
    val densidade = LocalDensity.current
    val logo = remember {
        runCatching { context.assets.open("icone.png").use { BitmapFactory.decodeStream(it)?.asImageBitmap() } }.getOrNull()
    }
    val semAnimacao = LocalSemAnimacao.current

    // Mesma sequência de aplicarFiltrosEBusca() do HTML: salvos, campo, classe e busca sobre as
    // entradas originais; com "Ordenar pelo português", uma cópia por tradução; depois a ordem
    // (categorias ou A–Z) e, em A–Z, o filtro de letra
    val resultado = remember(
        dic, estado.aba, estado.busca, salvos.toList(), estado.filtroCampo, estado.filtroClasse,
        estado.ordenarTraducao, estado.organizarAZ, estado.filtroLetra,
    ) {
        val chave = normalizar(estado.busca.trim())
        val base = dic.entradas.filter { e ->
            (estado.aba != Aba.SALVOS || e.id in salvos) &&
                (estado.filtroCampo.isEmpty() || e.pertenceA(estado.filtroCampo)) &&
                (estado.filtroClasse.isEmpty() || e.classe == estado.filtroClasse) &&
                (chave.isEmpty() || e.chaveBusca.contains(chave))
        }
        val ordenadas = ordenar(if (estado.ordenarTraducao) expandirPorTraducao(base) else base, estado.organizarAZ, dic.config)
        if (!estado.organizarAZ) {
            Resultado(ordenadas, emptyList())
        } else {
            val letras = ordenadas.map { letraDe(it) }.distinct()
            val letra = estado.filtroLetra.takeIf { it in letras }.orEmpty()
            Resultado(if (letra.isEmpty()) ordenadas else ordenadas.filter { letraDe(it) == letra }, letras)
        }
    }
    val filtradas = resultado.entradas
    // A letra escolhida que deixou de existir (outra busca ou filtro) é esquecida, como no HTML
    SideEffect {
        estado.sequencia = filtradas
        if (estado.filtroLetra.isNotEmpty() && estado.filtroLetra !in resultado.letras) estado.filtroLetra = ""
    }
    // Leitor de tela: quantos itens a busca ou o filtro encontrou (anunciar do HTML)
    LaunchedEffect(estado) {
        snapshotFlow { listOf(estado.busca, estado.filtroCampo, estado.filtroClasse, estado.filtroLetra, estado.aba) }
            .drop(1).collect {
                val n = estado.sequencia.size
                anunciar(view, if (n == 0) "Nenhum resultado encontrado." else "$n ${if (n == 1) "item encontrado" else "itens encontrados"}.")
            }
    }
    // No celular, a escolha do usuário; no tablet, quantas couberem na largura (Faixa.kt)
    val janela = LocalJanela.current
    val colunas = if (estado.aba == Aba.LISTA) 1 else colunasDosCards(janela, estado.colunas)
    val subcampos = remember(dic) { subcamposPorCampo(dic.entradas) }
    val grupos = remember(filtradas, colunas, estado.colapsados, estado.organizarAZ) {
        montarGrupos(filtradas, colunas, estado.colapsados, estado.organizarAZ, subcampos)
    }

    // Topo que some ao rolar, como configurarTopoAutoOcultavel() do HTML, e o botão de voltar ao topo
    val limiar = with(densidade) { 8.dp.toPx() }
    val alturaTopo = with(densidade) { 180.dp.toPx() }
    val conexao = remember(estado, a11y) {
        object : NestedScrollConnection {
            var acumulado = 0f
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = -available.y
                if (delta > 0) estado.mostrarTopo = false
                else if (delta < 0 && estado.lista.canScrollBackward) estado.mostrarTopo = true
                if ((acumulado > 0 && delta < 0) || (acumulado < 0 && delta > 0)) acumulado = 0f
                acumulado += delta
                val longeDoTopo = estado.lista.firstVisibleItemIndex > 0 || estado.lista.firstVisibleItemScrollOffset > alturaTopo
                // Digitando: a barra fica. Com o teclado já fechado (Voltar), volta a recolher
                // mesmo com a busca ainda focada
                if (estado.buscaFocada && estado.tecladoAberto) {
                    estado.oculto = false
                } else if (acumulado > limiar && longeDoTopo) {
                    // "Manter barra superior fixa": só fica compacta (html.a11y-barra-fixa)
                    estado.oculto = !a11y.barraFixa; estado.compacto = true; acumulado = 0f
                } else if (acumulado < -limiar) {
                    estado.oculto = false; estado.compacto = longeDoTopo; acumulado = 0f
                }
                return Offset.Zero
            }
        }
    }
    LaunchedEffect(estado) {
        snapshotFlow { estado.lista.firstVisibleItemIndex == 0 && estado.lista.firstVisibleItemScrollOffset <= 4 }
            .collect { noTopo -> if (noTopo) { estado.oculto = false; estado.compacto = false; estado.mostrarTopo = false } }
    }
    // Nova busca, filtro ou ordem: volta ao início (a primeira emissão é só o valor atual, ao voltar de outra tela)
    LaunchedEffect(estado) {
        snapshotFlow { listOf(estado.busca, estado.filtroCampo, estado.filtroClasse, estado.filtroLetra, estado.ordenarTraducao, estado.organizarAZ) }
            // requestScrollToItem: vale no próximo layout e ignora a posição guardada pela chave
            // do primeiro item (senão o aviso do filtro, novo no topo, ficaria acima da tela)
            .drop(1).collect { estado.retornos.clear(); estado.lista.requestScrollToItem(0) }
    }
    LaunchedEffect(a11y.barraFixa) { if (a11y.barraFixa) estado.oculto = false }

    // Índice de cada linha dentro da LazyColumn (há itens iniciais e espaçadores antes dos campos)
    val mostrarApagar = estado.aba == Aba.SALVOS && salvos.isNotEmpty()
    val temAviso = estado.temFiltroCategoria
    val indices = remember(grupos, mostrarApagar, temAviso) {
        var i = (if (temAviso) 1 else 0) + (if (mostrarApagar) 1 else 0)
        grupos.linhas.mapIndexed { n, l -> if (l is Linha.TituloCampo && n > 0) i++; i++ }
    }
    // Altura do título do campo grudado no topo: os demais destinos param logo abaixo dele (scroll-margin-top)
    var alturaCampo by remember { mutableIntStateOf(0) }

    fun rolar(indice: Int, deslocamento: Int) {
        escopo.launch {
            if (semAnimacao) estado.lista.scrollToItem(indice, deslocamento) else estado.lista.animateScrollToItem(indice, deslocamento)
        }
    }

    // irParaCategoria do HTML: as pílulas e os nomes em Categorias rolam até o título em vez de
    // filtrar, abrem os níveis recolhidos e destacam o título
    fun irParaCategoria(caminho: String) {
        if (caminho.isEmpty()) {
            rolar(0, 0)
            return
        }
        val alvo = normalizarCaminho(caminho)
        fun pertence(c: String) = c == alvo || c.startsWith("$alvo|")
        val existe = filtradas.any { pertence(normalizarCaminho(valoresDe(it, estado.organizarAZ).joinToString("|"))) }
        if (!existe) {
            Avisos.mostrar("“${caminho.substringAfterLast('|')}” não aparece nos resultados atuais.")
            return
        }
        estado.colapsados = estado.colapsados.filterNot { c ->
            val n = normalizarCaminho(c)
            alvo == n || alvo.startsWith("$n|")
        }.toSet()
        estado.alvoCategoria = alvo
    }
    LaunchedEffect(estado.alvoCategoria, grupos) {
        val alvo = estado.alvoCategoria ?: return@LaunchedEffect
        estado.alvoCategoria = null
        val n = grupos.titulos.firstOrNull { (c, _) -> c == alvo || c.startsWith("$alvo|") }?.second ?: return@LaunchedEffect
        val linha = grupos.linhas[n]
        val caminho = when (linha) {
            is Linha.TituloCampo -> linha.caminho
            is Linha.Titulo -> linha.caminho
            else -> return@LaunchedEffect
        }
        estado.oculto = false
        rolar(indices[n], if (linha is Linha.TituloCampo) 0 else -alturaCampo)
        estado.tituloDestacado = caminho to System.nanoTime()
    }

    // irParaRelacaoNaLista: no modo Lista, o termo relacionado é levado à tela (e o voltar
    // devolve ao verbete de origem); fora dos resultados atuais, abre a entrada
    fun irParaRelacao(id: String) {
        val n = grupos.linhas.indexOfFirst { it is Linha.Itens && it.entradas.any { e -> e.id == id } }
        if (estado.aba != Aba.LISTA || n < 0) {
            navegar(Tela.Detalhe(id))
            return
        }
        val e = (grupos.linhas[n] as Linha.Itens).entradas.first { it.id == id }
        estado.retornos.add(estado.lista.firstVisibleItemIndex to estado.lista.firstVisibleItemScrollOffset)
        rolar(indices[n], -alturaCampo)
        estado.entradaDestacada = e.chave to System.nanoTime()
    }
    val algumaJanela = estado.categoriasAberta || estado.ajustesAberto || estado.temaAberto

    fun irParaAba(aba: Aba) {
        if (aba != estado.aba) {
            estado.aba = aba
            estado.retornos.clear()
            escopo.launch { estado.lista.scrollToItem(0) }
        }
        estado.oculto = false
    }

    // Voltar, do mais fraco ao mais forte (o último BackHandler ativo é o que vale):
    // aba Lista/Salvos → Cards; na Lista, de volta ao verbete de origem; fechar Categorias.
    // O HTML faz o mesmo em window.csv2dmliVoltar.
    BackHandler(enabled = !algumaJanela && estado.aba != Aba.CARDS) { irParaAba(Aba.CARDS) }
    BackHandler(enabled = !algumaJanela && estado.aba == Aba.LISTA && estado.retornos.isNotEmpty()) {
        val (indice, deslocamento) = estado.retornos.removeAt(estado.retornos.lastIndex)
        escopo.launch { estado.lista.scrollToItem(indice, deslocamento) }
    }
    BackHandler(enabled = estado.categoriasAberta) { estado.categoriasAberta = false }

    Box(Modifier.fillMaxSize().background(p.fundo)) {
        Column(Modifier.fillMaxSize()) {
            Cabecalho(
                dic.config, logo, estado,
                abrirAcessibilidade = { estado.temaAberto = true },
                abrirInfo = { navegar(Tela.Info(SecaoInfo.INTRODUCAO)) },
            )
            Box(Modifier.weight(1f).nestedScroll(conexao)) {
                Conteudo(
                    grupos, indices, colunas, estado, acoes, salvos, alternarSalvo, apagarSalvos, navegar,
                    medirCampo = { alturaCampo = it }, irParaCategoria = ::irParaCategoria, irParaRelacao = ::irParaRelacao,
                )
                PlayerFlutuante(acoes, Modifier.matchParentSize())
                BotaoFlutuante(
                    estado.mostrarTopo, Icones.SetaCima, "Voltar ao topo",
                    Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 22.dp),
                ) { rolar(0, 0) }
            }
            BarraAbas(
                estado.aba, estado.categoriasAberta, salvos.size, estado.organizarAZ, ::irParaAba,
                abrirCategorias = { acoes.fecharVideo(); estado.categoriasAberta = true },
                abrirAjustes = { estado.ajustesAberto = true },
            )
        }
        val dur = duracao(400)
        // Tablet: Categorias vira painel lateral à direita (480 dp), sobre o conteúdo escurecido,
        // em vez de tela cheia. No HTML: .tela-categorias e .categorias-overlay na faixa de tablet.
        val categoriasLateral = LocalJanela.current.faixa.tablet
        if (categoriasLateral) {
            AnimatedVisibility(
                visible = estado.categoriasAberta,
                enter = if (semAnimacao) EnterTransition.None else fadeIn(tween(dur)),
                exit = if (semAnimacao) ExitTransition.None else fadeOut(tween(dur)),
            ) {
                Box(
                    Modifier.fillMaxSize().background(Color(0x80140F0A))
                        .clickable(remember { MutableInteractionSource() }, indication = null) { estado.categoriasAberta = false },
                )
            }
        }
        AnimatedVisibility(
            visible = estado.categoriasAberta,
            modifier = if (categoriasLateral) Modifier.align(Alignment.TopEnd).widthIn(max = 480.dp) else Modifier,
            enter = if (semAnimacao) EnterTransition.None
                else if (categoriasLateral) slideInHorizontally(tween(dur, easing = EaseDrawer)) { it }
                else slideInVertically(tween(dur, easing = EaseDrawer)) { it },
            exit = if (semAnimacao) ExitTransition.None
                else if (categoriasLateral) slideOutHorizontally(tween(dur, easing = EaseDrawer)) { it }
                else slideOutVertically(tween(dur, easing = EaseDrawer)) { it },
        ) {
            TelaCategorias(
                dic, estado.organizarAZ, resultado.letras,
                atual = if (estado.organizarAZ) estado.filtroLetra else estado.filtroCampo,
                temFiltro = estado.temFiltroCategoria,
                fechar = { estado.categoriasAberta = false },
                irPara = { caminho -> estado.categoriasAberta = false; irParaCategoria(caminho) },
                filtrar = { nome ->
                    // selecionarCategoria do HTML: filtra (ou desfaz, se já era o filtro) e fecha
                    if (estado.organizarAZ) estado.filtroLetra = nome else estado.filtroCampo = nome
                    estado.categoriasAberta = false
                },
                limpar = { estado.categoriasAberta = false; estado.limparFiltroCategoria() },
            )
        }
    }
    if (estado.ajustesAberto) {
        PainelAjustes(dic, estado, acoes.midias, navegar, abrirTema = { estado.temaAberto = true }) { estado.ajustesAberto = false }
    }
    if (estado.temaAberto) PainelAcessibilidade(a11y) { estado.temaAberto = false }
}

// ─── Topo ──────────────────────────────────────────────────────────────────────

@Composable
private fun Cabecalho(config: Config, logo: ImageBitmap?, estado: EstadoPrincipal, abrirAcessibilidade: () -> Unit, abrirInfo: () -> Unit) {
    val p = LocalPaleta.current
    val semAnimacao = LocalSemAnimacao.current
    val dur = duracao(250)
    val entrar = if (semAnimacao) EnterTransition.None else expandVertically(tween(dur, easing = EaseBarra), expandFrom = Alignment.Top) + fadeIn(tween(dur))
    val sair = if (semAnimacao) ExitTransition.None else shrinkVertically(tween(dur, easing = EaseBarra), shrinkTowards = Alignment.Top) + fadeOut(tween(dur))
    // Com a barra fora da tela, a faixa da barra de status fica na cor do fundo (como no HTML)
    val faixa by animateColorAsState(if (estado.oculto) p.fundo else p.primaria, tween(dur), label = "faixa")
    // padding-top: max(12px, env(safe-area-inset-top)): a faixa da barra de status já conta como
    // a margem de cima; só o que faltar para 12 dp entra abaixo dela
    val barraStatus = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val folgaTopo = (12.dp - barraStatus).coerceAtLeast(0.dp)
    Column(
        Modifier.fillMaxWidth().zIndexSombra(!estado.oculto).background(faixa).statusBarsPadding(),
    ) {
        AnimatedVisibility(visible = !estado.oculto, enter = entrar, exit = sair) {
            // border-bottom: 1px solid var(--cor-borda) do .topo-mobile
            Column(
                Modifier.background(p.primaria)
                    .drawBehind { drawLine(p.borda, Offset(0f, size.height - 0.5.dp.toPx()), Offset(size.width, size.height - 0.5.dp.toPx()), 1.dp.toPx()) }
                    .padding(start = 16.dp, end = 16.dp, top = folgaTopo, bottom = 12.dp),
            ) {
                AnimatedVisibility(visible = !estado.compacto, enter = entrar, exit = sair) {
                    LinhaMarca(config, logo, Modifier.padding(bottom = 12.dp))
                }
                if (LocalJanela.current.faixa == Faixa.LARGA) {
                    // Tablet deitado: 2 linhas em vez de 3 (falta altura em paisagem). A busca vai
                    // para a linha das ferramentas, entre [cards · Detalhes] e [acessibilidade ·
                    // informações], como o @media (min-width: 840px) do .topo-mobile no HTML
                    Ferramentas(estado, abrirAcessibilidade, abrirInfo) {
                        CampoBusca(estado, Modifier.weight(1f).padding(horizontal = 8.dp))
                    }
                } else {
                    CampoBusca(estado)
                    Spacer(Modifier.height(12.dp))
                    Ferramentas(estado, abrirAcessibilidade, abrirInfo)
                }
            }
        }
    }
}

/** Sombra do .topo-mobile (0 2px 10px) enquanto a barra está na tela. */
private fun Modifier.zIndexSombra(visivel: Boolean): Modifier =
    if (visivel) this.shadow(6.dp, RectangleShape, clip = false) else this

@Composable
private fun LinhaMarca(config: Config, logo: ImageBitmap?, modifier: Modifier) {
    val p = LocalPaleta.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (logo != null) {
            // Logo em proporção livre (como .dicionario-icone-img do HTML): altura fixa,
            // largura proporcional limitada para não espremer o título
            val largura = (40f * logo.width / logo.height).coerceIn(16f, 160f)
            Image(logo, null, Modifier.height(40.dp).width(largura.dp), contentScale = ContentScale.Fit)
        }
        Column(Modifier.weight(1f)) {
            Text(
                config.nome, color = p.contraste, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                letterSpacing = (-0.2).sp, lineHeight = 1.25.em, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            val subtitulo = when {
                config.versaoApp.isNotBlank() && config.ano.isNotBlank() -> "Versão ${config.versaoApp} (${config.ano})"
                config.versaoApp.isNotBlank() -> "Versão ${config.versaoApp}"
                else -> config.ano
            }
            if (subtitulo.isNotBlank()) Text(subtitulo, color = p.contraste.copy(alpha = 0.8f), fontSize = 12.sp)
        }
    }
}

@Composable
private fun CampoBusca(estado: EstadoPrincipal, modifier: Modifier = Modifier) {
    val p = LocalPaleta.current
    val foco = LocalFocusManager.current
    // Teclado na tela: a barra superior só fica presa ao rolar enquanto se digita (ver a conexão
    // de rolagem). Não soltar o foco quando o teclado fecha: com texto digitado, o teclado do
    // Android 13 (Samsung) reabre sozinho. A altura do teclado só chega até o Android 10 com
    // windowSoftInputMode="adjustResize" no manifesto.
    val tecladoAberto = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    SideEffect { estado.tecladoAberto = tecladoAberto }
    // Foco: anel de 3px na cor de acento por fora (.topo-mobile .campo-busca:focus-within)
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp)
            .drawBehind {
                if (estado.buscaFocada) {
                    val anel = 3.dp.toPx()
                    drawRoundRect(
                        p.acento, Offset(-anel, -anel), Size(size.width + 2 * anel, size.height + 2 * anel),
                        CornerRadius(size.height / 2 + anel),
                    )
                }
            }
            .clip(RoundedCornerShape(50)).background(p.superficie)
            .padding(start = 17.dp, end = 7.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icone(Icones.Busca, p.textoSecundario, 18.dp)
        Box(Modifier.weight(1f).padding(vertical = 10.dp)) {
            // O placeholder fica sempre (invisível com texto): o BasicTextField de uma linha não
            // aplica o line-height e a barra encolheria ao digitar
            Text(
                "Buscar termo ou tradução…", color = if (estado.busca.isEmpty()) p.textoSecundario.copy(alpha = 0.8f) else Color.Transparent,
                fontSize = 16.sp, lineHeight = 1.55.em, maxLines = 1,
                modifier = if (estado.busca.isEmpty()) Modifier else Modifier.clearAndSetSemantics {},
            )
            BasicTextField(
                value = estado.busca,
                onValueChange = { estado.busca = it },
                singleLine = true,
                textStyle = TextStyle(color = p.texto, fontSize = 16.sp, lineHeight = 1.55.em),
                cursorBrush = SolidColor(p.primaria),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { foco.clearFocus() }),
                modifier = Modifier.fillMaxWidth().onFocusChanged { estado.buscaFocada = it.isFocused }
                    .semantics { contentDescription = "Buscar termo no dicionário" },
            )
        }
        if (estado.busca.isNotEmpty()) {
            Box(
                Modifier.size(36.dp).tocavel(0.94f, descricao = "Limpar busca") { estado.busca = "" }.clip(CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icone(Icones.Fechar, p.textoSecundario, 18.dp) }
        }
    }
}

/** [busca]: no tablet deitado, a busca no meio da linha (no lugar do espaço entre os grupos). */
@Composable
private fun Ferramentas(
    estado: EstadoPrincipal, abrirAcessibilidade: () -> Unit, abrirInfo: () -> Unit,
    busca: (@Composable RowScope.() -> Unit)? = null,
) {
    val p = LocalPaleta.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // Colunas dos cards (seg-colunas); no modo Lista não têm efeito e somem (body.visao-lista)
        if (estado.aba != Aba.LISTA) {
            // No tablet a escolha é o tamanho do card, não o número de colunas (Faixa.kt)
            val rotulos = rotulosCards(LocalJanela.current.faixa.tablet)
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.18f)).padding(3.dp)
                    .semantics { contentDescription = rotulos.grupo },
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                listOf(1 to Icones.Coluna1, 2 to Icones.Coluna2).forEach { (n, icone) ->
                    val ativo = estado.colunas == n
                    Box(
                        Modifier.size(42.dp, 38.dp)
                            .tocavel(0.97f, descricao = if (n == 1) rotulos.opcao1 else rotulos.opcao2) { estado.mudarColunas(n) }
                            .clip(RoundedCornerShape(50)).background(if (ativo) p.contraste else Color.Transparent)
                            .semantics { selected = ativo },
                        contentAlignment = Alignment.Center,
                    ) { Icone(icone, if (ativo) p.primaria else p.contraste, 20.dp, traco = 1.1f) }
                }
            }
        }
        // "Detalhes": classe gramatical e transcrição (chip-topo)
        val detalhes = estado.detalhes
        Row(
            Modifier.height(44.dp)
                .tocavel(0.97f, descricao = "Mostrar classe gramatical e transcrição") { estado.alternarDetalhes() }
                .clip(RoundedCornerShape(50))
                .background(if (detalhes) p.contraste else Color.Transparent)
                .border(1.dp, if (detalhes) Color.Transparent else p.contraste.copy(alpha = 0.45f), RoundedCornerShape(50))
                .semantics { selected = detalhes }
                .padding(start = 12.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val cor = if (detalhes) p.primaria else p.contraste
            Icone(Icones.Olho, cor, 20.dp)
            Text("Detalhes", color = cor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        if (busca != null) busca() else Spacer(Modifier.weight(1f))
        BotaoTopo(Icones.Acessibilidade, "Acessibilidade", abrirAcessibilidade)
        BotaoTopo(Icones.Info, "Informações", abrirInfo)
    }
}

@Composable
private fun BotaoTopo(icone: DesenhoIcone, descricao: String, onClick: () -> Unit) {
    val p = LocalPaleta.current
    Box(
        Modifier.size(44.dp).tocavel(0.94f, descricao = descricao, onClick = onClick)
            .clip(CircleShape).background(p.contraste.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) { Icone(icone, p.contraste, 22.dp) }
}

// ─── Barra de abas ─────────────────────────────────────────────────────────────

@Composable
private fun BarraAbas(
    aba: Aba, categoriasAberta: Boolean, totalSalvos: Int, organizarAZ: Boolean, escolher: (Aba) -> Unit,
    abrirCategorias: () -> Unit, abrirAjustes: () -> Unit,
) {
    val p = LocalPaleta.current
    Row(
        Modifier.fillMaxWidth().background(p.superficie)
            .drawBehind { drawLine(p.borda, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) }
            .navigationBarsPadding().padding(horizontal = 4.dp, vertical = 6.dp),
    ) {
        BotaoAba(Icones.Cards, "Cards", !categoriasAberta && aba == Aba.CARDS) { escolher(Aba.CARDS) }
        BotaoAba(Icones.Lista, "Lista", !categoriasAberta && aba == Aba.LISTA) { escolher(Aba.LISTA) }
        BotaoAba(Icones.Salvo, "Salvos", !categoriasAberta && aba == Aba.SALVOS, selo = totalSalvos) { escolher(Aba.SALVOS) }
        BotaoAba(Icones.Categorias, if (organizarAZ) "Letras" else "Categorias", categoriasAberta, onClick = abrirCategorias)
        BotaoAba(Icones.Ajustes, "Ajustes", false, onClick = abrirAjustes)
    }
}

@Composable
private fun RowScope.BotaoAba(icone: DesenhoIcone, rotulo: String, ativo: Boolean, selo: Int = 0, onClick: () -> Unit) {
    val p = LocalPaleta.current
    val cor = if (ativo) p.primaria else p.textoSecundario
    val interacao = remember { MutableInteractionSource() }
    Column(
        Modifier.weight(1f).defaultMinSize(minHeight = 52.dp).clip(RoundedCornerShape(Raios.pequeno))
            .aoPressionar(interacao, 0.94f)
            .clickable(interacao, indication = null, role = Role.Tab, onClick = onClick)
            .semantics { selected = ativo; contentDescription = if (selo > 0) "$rotulo, $selo" else rotulo }
            .padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        Box(contentAlignment = Alignment.TopCenter) {
            Icone(icone, cor, 24.dp)
            if (selo > 0) {
                // .tabbar-selo: top 2px, left 50% + 8px
                Text(
                    selo.toString(), color = p.acentoContraste, fontSize = 12.sp, fontWeight = FontWeight.Bold, lineHeight = 14.sp,
                    modifier = Modifier.offset(x = 20.dp, y = (-6).dp).clip(RoundedCornerShape(50)).background(p.acento)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        Text(rotulo, color = cor, fontSize = 12.sp, fontWeight = if (ativo) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1)
    }
}

// ─── Conteúdo agrupado ─────────────────────────────────────────────────────────

@Composable
private fun Conteudo(
    grupos: Grupos,
    indices: List<Int>,
    colunas: Int,
    estado: EstadoPrincipal,
    acoes: AcoesMidia,
    salvos: List<String>,
    alternarSalvo: (String) -> Unit,
    apagarSalvos: () -> Unit,
    navegar: (Tela) -> Unit,
    medirCampo: (Int) -> Unit,
    irParaCategoria: (String) -> Unit,
    irParaRelacao: (String) -> Unit,
) {
    val escopo = rememberCoroutineScope()
    val mostrarApagar = estado.aba == Aba.SALVOS && salvos.isNotEmpty()
    var confirmarApagar by remember { mutableStateOf(false) }
    // Campo grudado no topo e o subcampo que já passou por baixo dele ("Animais › Aves"),
    // como atualizarTitulosFixados() do HTML
    var alturaCampo by remember { mutableIntStateOf(0) }
    val densidade = LocalDensity.current
    val fixo by remember(grupos, indices, densidade) {
        derivedStateOf {
            val lista = estado.lista
            val primeiro = lista.firstVisibleItemIndex
            var campo = -1
            for (n in grupos.linhas.indices) {
                if (indices[n] > primeiro) break
                if (grupos.linhas[n] is Linha.TituloCampo) campo = n
            }
            if (campo < 0 || (indices[campo] == primeiro && lista.firstVisibleItemScrollOffset == 0)) return@derivedStateOf null
            val posicoes = lista.layoutInfo.visibleItemsInfo.associate { it.index to it.offset }
            var sub: Linha.Titulo? = null
            for (n in campo + 1 until grupos.linhas.size) {
                val linha = grupos.linhas[n]
                if (linha is Linha.TituloCampo) break
                val i = indices[n]
                // No HTML conta o topo do próprio título (a margem fica fora): aqui o item inclui
                // o padding de cima de TituloNivel, que é descontado
                val folga = if (linha is Linha.Titulo) with(densidade) {
                    ((if (linha.nivelVisual <= 1) 12.dp else 8.dp) + (if (estado.aba == Aba.LISTA) 0.dp else 12.dp)).roundToPx()
                } else 0
                if (i >= primeiro && (posicoes[i] ?: Int.MAX_VALUE) + folga > alturaCampo + with(densidade) { 1.dp.roundToPx() }) break
                if (linha is Linha.Titulo) sub = linha
            }
            val nomes = sub?.caminho?.split('|')?.drop(1)?.filter { it.isNotEmpty() && it != "Geral" }.orEmpty()
            CampoFixo(campo, if (nomes.isEmpty()) "" else "› " + nomes.joinToString(" › "))
        }
    }

    // Nos cards, títulos e atalhos são itens da grade (.grid-container, gap 12px): o vão soma à
    // margem de cada um. Na lista a grade vira bloco e não há vão
    val vaoGrade = if (estado.aba == Aba.LISTA) 0.dp else 12.dp
    LazyColumn(
        state = estado.lista,
        // O primeiro título de campo tem margin-top 4px (.grid-container > .cat-n0:first-child)
        contentPadding = PaddingValues(
            start = 14.dp, end = 14.dp, bottom = 28.dp,
            top = 12.dp + if (grupos.linhas.firstOrNull() is Linha.TituloCampo) 4.dp else 0.dp,
        ),
        modifier = Modifier.fillMaxSize(),
    ) {
        // Aviso de filtro ativo com "Limpar filtro" (.aviso-filtro)
        if (estado.temFiltroCategoria) {
            item(key = "aviso-filtro") {
                val partes = listOfNotNull(
                    estado.filtroCampo.ifEmpty { null },
                    if (estado.organizarAZ && estado.filtroLetra.isNotEmpty()) "letra ${estado.filtroLetra}" else null,
                )
                AvisoFiltro(partes.joinToString(" · ")) { estado.limparFiltroCategoria() }
            }
        }
        if (mostrarApagar) {
            item(key = "apagar") {
                Box(Modifier.fillMaxWidth().padding(bottom = 16.dp), contentAlignment = Alignment.CenterEnd) {
                    Botao("Apagar todos os salvos", EstiloBotao.PERIGO) { confirmarApagar = true }
                }
            }
        }
        if (grupos.linhas.isEmpty()) {
            item(key = "vazio") {
                val salvosVazio = estado.aba == Aba.SALVOS
                EstadoVazio(
                    if (salvosVazio) Icones.Salvo else Icones.Busca,
                    if (salvosVazio) "Nenhum item salvo ainda" else "Nenhum item encontrado",
                    if (salvosVazio) "Toque no marcador de um verbete para guardá-lo aqui." else "Tente ajustar os filtros ou o termo de busca.",
                )
            }
        }
        grupos.linhas.forEachIndexed { n, linha ->
            when (linha) {
                is Linha.TituloCampo -> {
                    // margin-top 20 (o primeiro, 4) fora do título, para não sobrar faixa quando ele gruda
                    if (n > 0) item(key = "esp:" + linha.caminho) { Spacer(Modifier.height(20.dp + vaoGrade)) }
                    stickyHeader(key = linha.chave) {
                        val atual = fixo?.takeIf { it.linha == n }
                        val destaque = estado.tituloDestacado?.takeIf { it.first == linha.caminho }
                        TituloCampo(
                            linha, fixado = atual != null, sub = atual?.sub.orEmpty(), destaque = destaque,
                            medir = { alturaCampo = it; medirCampo(it) },
                        ) {
                            estado.alternarColapso(linha.caminho)
                            // Recolher leva o título à posição real dele (reposicionarTituloFixado)
                            if (atual != null) escopo.launch { estado.lista.scrollToItem(indices[n]) }
                        }
                    }
                }
                is Linha.Subcampos -> item(key = linha.chave) { AtalhosSubcampos(linha.itens, vaoGrade, irParaCategoria) }
                is Linha.Titulo -> item(key = linha.chave) {
                    val destaque = estado.tituloDestacado?.takeIf { it.first == linha.caminho }
                    TituloNivel(linha, destaque, vaoGrade) { estado.alternarColapso(linha.caminho) }
                }
                is Linha.Itens -> item(key = linha.chave) {
                    if (estado.aba == Aba.LISTA) {
                        val e = linha.entradas.first()
                        val destaque = estado.entradaDestacada?.takeIf { it.first == e.chave }
                        VerbeteLista(
                            e, estado.detalhes, estado.organizarAZ, e.id in salvos, destaque, { alternarSalvo(e.id) },
                            acoes, navegar, irParaRelacao,
                        )
                    } else {
                        LinhaCards(
                            linha.entradas, colunas, compacto = estado.colunas == 2, estado.detalhes, estado.aba == Aba.SALVOS, acoes,
                        ) { navegar(Tela.Detalhe(it.chave)) }
                    }
                }
            }
        }
    }

    if (confirmarApagar) {
        Confirmacao(
            "Tem certeza que deseja apagar todos os itens salvos?", "Apagar", fechar = { confirmarApagar = false },
        ) {
            apagarSalvos()
            Avisos.mostrar("Todos os itens salvos foram apagados.")
        }
    }
}

/** Diálogo de confirmação (confirm() do HTML) nas cores do app. */
@Composable
fun Confirmacao(texto: String, confirmar: String, fechar: () -> Unit, acao: () -> Unit) {
    val p = LocalPaleta.current
    AlertDialog(
        onDismissRequest = fechar,
        containerColor = p.superficie,
        shape = RoundedCornerShape(Raios.grande),
        text = { Text(texto, color = p.texto, fontSize = 16.sp) },
        confirmButton = { Botao(confirmar, EstiloBotao.PRIMARIO) { fechar(); acao() } },
        dismissButton = { Botao("Cancelar", EstiloBotao.CONTORNO, onClick = fechar) },
    )
}

/** .aviso-filtro: "Filtrando por X" com o botão "Limpar filtro". */
@Composable
private fun AvisoFiltro(nome: String, limpar: () -> Unit) {
    val p = LocalPaleta.current
    val forma = RoundedCornerShape(Raios.normal)
    Row(
        Modifier.fillMaxWidth().padding(bottom = 20.dp).clip(forma).background(p.primariaClara).border(1.dp, p.borda, forma)
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            buildAnnotatedString {
                append("Filtrando por ")
                withStyle(SpanStyle(color = p.primaria, fontWeight = FontWeight.Bold)) { append(nome) }
            },
            color = p.texto, fontSize = 15.sp, modifier = Modifier.weight(1f),
        )
        // .btn-limpar-filtro: pílula com borda na primária
        Row(
            Modifier.heightIn(min = 40.dp).tocavel(0.97f, descricao = "Limpar filtro", onClick = limpar)
                .clip(RoundedCornerShape(50)).border(1.dp, p.primaria, RoundedCornerShape(50)).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icone(Icones.Fechar, p.primaria, 16.dp)
            Text("Limpar filtro", color = p.primaria, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** .sem-resultados: quadro com o símbolo, o título e a dica. */
@Composable
private fun EstadoVazio(icone: DesenhoIcone, titulo: String, texto: String) {
    val p = LocalPaleta.current
    val forma = RoundedCornerShape(Raios.grande)
    Column(
        Modifier.fillMaxWidth().clip(forma).background(p.superficie).border(1.dp, p.borda, forma)
            .padding(horizontal = 24.dp, vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(p.primariaClara), contentAlignment = Alignment.Center) {
            Icone(icone, p.primaria, 30.dp, traco = 1.1f)
        }
        Spacer(Modifier.height(14.dp))
        Text(titulo, color = p.texto, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(6.dp))
        Text(texto, color = p.textoSecundario, fontSize = 16.sp, textAlign = TextAlign.Center)
    }
}

private data class CampoFixo(val linha: Int, val sub: String)

/**
 * Nível 0 · campo semântico ou letra, fixo no topo enquanto o grupo rola (.cat-n0). Grudado,
 * vira só indicação de lugar: sem a seta, com o subcampo atual e sem recolher ao toque.
 */
@Composable
private fun TituloCampo(
    linha: Linha.TituloCampo, fixado: Boolean, sub: String, destaque: Any?, medir: (Int) -> Unit, alternar: () -> Unit,
) {
    val p = LocalPaleta.current
    val giro by animateFloatAsState(if (linha.colapsado) -90f else 0f, tween(duracao(200)), label = "seta")
    val opacidadeSeta by animateFloatAsState(if (fixado) 0f else 1f, tween(duracao(150)), label = "setaFixa")
    val brilho = intensidadeDestaque(destaque, 2400, 0.45f)
    // Grudado, ganha só uma sombra curta embaixo (box-shadow: 0 10px 14px -12px), sem linha
    val sombra by animateFloatAsState(if (fixado) 1f else 0f, tween(duracao(200)), label = "sombraCampo")
    val corSombra = Color.Black.copy(alpha = if (p.escuro) 0.9f else 0.32f)
    Box(
        Modifier.fillMaxWidth().sangriaLateral(SANGRIA_CAMPO).onSizeChanged { medir(it.height) }
            .drawBehind {
                if (sombra > 0f) {
                    val altura = 7.dp.toPx()
                    drawRect(
                        Brush.verticalGradient(listOf(corSombra.copy(alpha = corSombra.alpha * 0.55f * sombra), Color.Transparent), size.height, size.height + altura),
                        topLeft = Offset(0f, size.height), size = androidx.compose.ui.geometry.Size(size.width, altura),
                    )
                }
            }
            .background(p.fundo).padding(start = SANGRIA_CAMPO, end = SANGRIA_CAMPO, top = 8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(Raios.normal)).background(p.primaria.copy(alpha = 0.16f * brilho))
                .tocavel(1f, habilitado = !fixado, onClick = alternar)
                .semantics { heading(); contentDescription = "${linha.nome}, ${linha.total} termos, ${if (linha.colapsado) "recolhido" else "expandido"}" }
                .heightIn(min = 48.dp).padding(bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!fixado || opacidadeSeta > 0f) {
                Box(
                    Modifier.size(30.dp).opacidade(opacidadeSeta).clip(CircleShape).background(p.primariaClara),
                    contentAlignment = Alignment.Center,
                ) { Icone(Icones.Chevron, p.primaria, 16.dp, Modifier.girar(giro), traco = 1.4f) }
            }
            // Nome, subcampo atual (só grudado) e o contador colado ao nome
            Text(
                linha.nome, color = p.texto, fontSize = 21.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp, lineHeight = 1.25.em,
                maxLines = if (fixado) 1 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
            )
            // A contagem fica colada ao nome principal, antes da trilha (como no HTML), para não
            // parecer que se refere ao último subcampo
            Text(
                linha.total.toString(), color = p.primaria, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(p.primariaClara).padding(horizontal = 10.dp, vertical = 3.dp),
            )
            if (fixado && sub.isNotEmpty()) {
                Text(
                    sub, color = p.textoSecundario, fontSize = 15.75.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                )
            }
        }
    }
}

/** Margem lateral da lista, que o título do campo atravessa (--cat-sangria: 14px no celular). */
private val SANGRIA_CAMPO = 14.dp

/**
 * Faz o item ocupar a largura toda da lista, por cima do contentPadding lateral (margin negativa
 * do .cat-n0): grudado no topo, o fundo e a sombra vão de uma borda à outra da tela.
 */
private fun Modifier.sangriaLateral(sangria: androidx.compose.ui.unit.Dp): Modifier = layout { medivel, restricoes ->
    val extra = (sangria * 2).roundToPx()
    val largura = restricoes.maxWidth + extra
    val p = medivel.measure(restricoes.copy(minWidth = largura, maxWidth = largura))
    layout(restricoes.maxWidth, p.height) { p.place(-extra / 2, 0) }
}

/** Atalhos para os subcampos, abaixo do título do campo (.subcategorias-inline): rolam até eles. */
@Composable
private fun AtalhosSubcampos(itens: List<Pair<String, String>>, vaoGrade: Dp, ir: (String) -> Unit) {
    val p = LocalPaleta.current
    LazyRow(
        Modifier.fillMaxWidth().padding(top = 4.dp + vaoGrade),
        contentPadding = PaddingValues(top = 2.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(itens, key = { it.second }) { (nome, caminho) ->
            Text(
                nome, color = p.texto, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                modifier = Modifier.tocavel(0.97f) { ir(caminho) }.clip(RoundedCornerShape(50)).border(1.dp, p.bordaForte, RoundedCornerShape(50))
                    .heightIn(min = 36.dp).padding(horizontal = 14.dp, vertical = 7.dp),
            )
        }
    }
}

/** Níveis 1 (subcampo) e 2+ (rótulo com trilha "Pai › Filho"): .cat-n1 e .cat-n2. */
@Composable
private fun TituloNivel(linha: Linha.Titulo, destaque: Any?, vaoGrade: Dp, alternar: () -> Unit) {
    val p = LocalPaleta.current
    val giro by animateFloatAsState(if (linha.colapsado) -90f else 0f, tween(duracao(200)), label = "seta")
    val brilho = intensidadeDestaque(destaque, 2400, 0.45f)
    val n1 = linha.nivelVisual <= 1
    Row(
        Modifier.fillMaxWidth().padding(top = (if (n1) 12.dp else 8.dp) + vaoGrade)
            .clip(RoundedCornerShape(Raios.normal)).background(p.primaria.copy(alpha = 0.16f * brilho))
            .tocavel(1f, onClick = alternar)
            .semantics { heading() }.heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (n1) {
            Icone(Icones.Chevron, p.primariaHover, 18.dp, Modifier.girar(giro), traco = 1.2f)
            Text(
                buildAnnotatedString {
                    if (linha.trilha.isNotEmpty()) append(linha.trilha.joinToString(" › ") + " › ")
                    append(linha.nome)
                },
                color = p.primariaHover, fontSize = 18.sp, fontWeight = FontWeight.Bold, lineHeight = 1.3.em,
                modifier = Modifier.weight(1f, fill = false),
            )
        } else {
            Icone(Icones.Chevron, p.textoSecundario, 15.dp, Modifier.girar(giro), traco = 1.45f)
            Text(
                buildAnnotatedString {
                    if (linha.trilha.isNotEmpty()) append(linha.trilha.joinToString(" › ") + " › ")
                    withStyle(SpanStyle(color = p.texto)) { append(linha.nome) }
                },
                color = p.textoSecundario, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 1.35.em,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        Text(linha.total.toString(), color = p.textoSecundario, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

// ─── Cards e verbetes ──────────────────────────────────────────────────────────

@Composable
private fun LinhaCards(
    entradas: List<Entrada>, colunas: Int, compacto: Boolean, detalhes: Boolean, mostrarCategoria: Boolean, acoes: AcoesMidia,
    abrir: (Entrada) -> Unit,
) {
    // Tablet: a imagem do card compacto (3:2 na largura do card) não passa de 35% da altura da
    // janela (no HTML, body.densidade-2 .card-media { max-height: 35vh }); recorta em vez de crescer
    val janela = LocalJanela.current
    val alturaImagem = if (compacto && janela.faixa.tablet) {
        minOf((larguraDoCard(janela, colunas) - 22.dp) * 2f / 3f, (janela.alturaDp * 0.35f).dp)
    } else null
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Max).padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        entradas.forEach { e ->
            Cartao(e, compacto, detalhes, mostrarCategoria, acoes, Modifier.weight(1f).fillMaxHeight(), alturaImagem) { abrir(e) }
        }
        repeat(colunas - entradas.size) { Spacer(Modifier.weight(1f)) }
    }
}

/** Verbete do modo Lista (.entrada_lexical com lista.tmpl): faixa na primária e o marcador de salvar. */
@Composable
private fun VerbeteLista(
    e: Entrada, detalhes: Boolean, organizarAZ: Boolean, salvo: Boolean, destaque: Any?, alternarSalvo: () -> Unit,
    acoes: AcoesMidia, navegar: (Tela) -> Unit, abrirRelacao: (String) -> Unit,
) {
    val p = LocalPaleta.current
    val brilho = intensidadeDestaque(destaque, 1600, 0.35f)
    Box(
        // margin-bottom: 20px do .entrada_lexical (nada acima: o verbete encosta no título)
        Modifier.fillMaxWidth().padding(bottom = 20.dp)
            .background(p.primaria.copy(alpha = 0.14f * brilho))
            .drawBehind {
                // Faixa na primária com curva de 20dp no canto inferior esquerdo e, do fim da
                // curva, um traço que some em gradiente até 75% da largura (::before/::after do
                // HTML no celular e tablet; no desktop o HTML usa 45%).
                val traco = 2.dp.toPx()
                val raio = minOf(20.dp.toPx(), size.height / 2f)
                val meio = traco / 2f
                val faixa = Path().apply {
                    moveTo(meio, 0f)
                    lineTo(meio, size.height - raio)
                    arcTo(
                        Rect(meio, size.height - 2f * raio + meio, 2f * raio - meio, size.height - meio),
                        startAngleDegrees = 180f, sweepAngleDegrees = -90f, forceMoveTo = false,
                    )
                }
                drawPath(faixa, p.primaria, style = Stroke(width = traco))
                val fimTraco = raio + size.width * 0.75f
                drawRect(
                    Brush.horizontalGradient(listOf(p.primaria, Color.Transparent), startX = raio, endX = fimTraco),
                    topLeft = Offset(raio, size.height - traco), size = Size(fimTraco - raio, traco),
                )
            },
    ) {
        Verbete(
            e, LugarVerbete.LISTA, detalhes, mostrarCategoria = organizarAZ, acoes = acoes, navegar = navegar,
            abrirRelacao = abrirRelacao, modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 18.dp, bottom = 20.dp),
        )
        BotaoJanela(
            if (salvo) Icones.SalvoMarcado else Icones.Salvo, if (salvo) "Remover dos salvos" else "Salvar item",
            ativo = salvo, modifier = Modifier.align(Alignment.TopEnd).padding(top = 14.dp, end = 14.dp), onClick = alternarSalvo,
        )
    }
}
