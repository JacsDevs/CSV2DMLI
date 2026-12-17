package br.com.csv2dmli.nativo

import android.app.Activity
import android.graphics.Bitmap
import android.widget.TextView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import android.graphics.Canvas
import android.graphics.Paint
import android.text.Html
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.BulletSpan
import android.text.style.LeadingMarginSpan
import android.text.style.LineHeightSpan
import android.text.style.RelativeSizeSpan
import androidx.core.text.HtmlCompat
import kotlin.math.roundToInt
import androidx.core.view.WindowCompat
import com.google.android.play.core.assetpacks.model.AssetPackStatus
import kotlinx.coroutines.delay
import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.em

/** Telas do app; a pilha de navegação é uma lista (o botão voltar desempilha). */
sealed interface Tela {
    data object Lista : Tela
    /** Verbete aberto: [chave] da entrada (Entrada.chave; no modo português, a da cópia). */
    data class Detalhe(val chave: String) : Tela
    data class Foto(val caminho: String, val legenda: String) : Tela
    data class Info(val secao: SecaoInfo) : Tela
    /** Painel de mídias offline (abre por cima da tela atual). */
    data object Midias : Tela
}

/** Janelas de "Sobre" do HTML: modal-info, modal-citar, modal-referencias e modal-licenca. */
enum class SecaoInfo(val titulo: String) {
    INTRODUCAO("Informações e introdução"), CITAR("Como citar"), REFERENCIAS("Referências"), LICENCA("Licença"),
}

@Composable
fun App(prefs: Preferencias, midias: MidiasOffline, audio: ReprodutorAudio) {
    val context = LocalContext.current
    val dicionario by produceState<Result<Dicionario>?>(null) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { LeitorDados.carregar(context) }
        }
    }
    val a11y = remember { Acessibilidade(prefs) }
    val configPadrao = remember { Config("", "", "", "", "", emptyList(), "", Cores(), Cores()) }

    // Tamanho da janela (muda ao girar e no multijanela): decide a faixa celular/tablet
    val configuracao = LocalConfiguration.current
    val janela = Janela(configuracao.screenWidthDp, configuracao.screenHeightDp)

    TemaDicionario(dicionario?.getOrNull()?.config ?: configPadrao, a11y) {
        CompositionLocalProvider(LocalJanela provides janela) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            val resultado = dicionario
            when {
                resultado == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = LocalPaleta.current.primaria)
                }
                resultado.isFailure -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text("Não foi possível abrir os dados do dicionário.\n${resultado.exceptionOrNull()?.message ?: ""}")
                }
                else -> Navegacao(resultado.getOrThrow(), prefs, midias, audio, a11y)
            }
        }
        }
    }
}

/**
 * Assinatura do conteúdo da janela de informações (título, autoria, versão, ano, licença e
 * introdução), como abrirInformacoesNaPrimeiraVisita() do HTML.
 */
private fun assinaturaInfo(c: Config): String {
    val texto = listOf(c.nome, c.autor, c.versaoApp, c.ano, c.licenca.texto, c.licenca.url, c.introducao).joinToString("\u0001")
    var h = 5381
    for (ch in texto) h = (h shl 5) + h + ch.code
    return (h.toLong() and 0xffffffffL).toString(36)
}

/** Fundo claro pede ícones escuros na barra do sistema (luminância > 0,179, como estado() do HTML). */
private fun claro(c: Color) = c.luminance() > 0.179f

@Composable
private fun Navegacao(
    dic: Dicionario,
    prefs: Preferencias,
    midias: MidiasOffline,
    audio: ReprodutorAudio,
    a11y: Acessibilidade,
) {
    // A janela de informações abre sozinha na primeira visita ou quando o conteúdo muda
    val pilha = remember {
        val assinatura = assinaturaInfo(dic.config)
        val primeiraVez = prefs.infoVista != assinatura
        prefs.infoVista = assinatura
        mutableStateListOf<Tela>(Tela.Lista).apply { if (primeiraVez) add(Tela.Info(SecaoInfo.INTRODUCAO)) }
    }
    // Tela que acabou de sair (anima a saída) e o painel de mídias offline
    var saindo by remember { mutableStateOf<Pair<Int, Tela>?>(null) }
    var midiasAberto by remember { mutableStateOf(false) }
    var introMidias by remember { mutableStateOf(false) }
    val acoes = remember { AcoesMidia(midias, audio) }
    val navegar: (Tela) -> Unit = { tela ->
        if (tela == Tela.Midias) {
            midiasAberto = true
        } else {
            saindo = null
            if (tela is Tela.Detalhe || tela is Tela.Info) acoes.pararTudo()
            pilha.add(tela)
        }
    }
    val voltar: () -> Unit = {
        if (pilha.size > 1) {
            if (pilha.last() is Tela.Detalhe) acoes.pararTudo()
            saindo = pilha.lastIndex to pilha.removeAt(pilha.lastIndex)
        }
    }
    val salvos = remember { mutableStateListOf<String>().apply { addAll(prefs.salvos) } }
    val alternarSalvo: (String) -> Unit = { id ->
        if (id in salvos) {
            salvos.remove(id)
            Avisos.mostrar("Removido dos salvos")
        } else {
            salvos.add(id)
            Avisos.mostrar("Salvo!")
        }
        prefs.salvos = salvos.toSet()
    }
    val apagarSalvos: () -> Unit = {
        salvos.clear()
        prefs.salvos = emptySet()
    }
    val estadoPrincipal = remember { EstadoPrincipal(prefs) }
    val semAnimacao = LocalSemAnimacao.current

    // Ícones das barras do sistema conforme o que está por baixo delas (estado() do HTML)
    val p = LocalPaleta.current
    val view = LocalView.current
    val topo = pilha.last()
    val categoriasAberta = estadoPrincipal.categoriasAberta
    val topoOculto = estadoPrincipal.oculto
    SideEffect {
        val janela = (view.context as? Activity)?.window ?: return@SideEffect
        val (cima, baixo) = when (topo) {
            is Tela.Foto -> Color.Black to Color.Black
            is Tela.Lista -> when {
                categoriasAberta -> p.superficie to p.fundo
                topoOculto -> p.fundo to p.superficie
                else -> p.primaria to p.superficie
            }
            else -> p.superficie to p.superficie
        }
        WindowCompat.getInsetsController(janela, view).apply {
            isAppearanceLightStatusBars = claro(cima)
            isAppearanceLightNavigationBars = claro(baixo)
        }
    }
    // Mensagens das mídias offline viram avisos (toast)
    val aviso by midias.aviso
    LaunchedEffect(aviso) {
        aviso?.let { Avisos.mostrar(it); midias.aviso.value = null }
    }

    Box(Modifier.fillMaxSize()) {
        val coberta = topo != Tela.Lista
        Box(Modifier.fillMaxSize().then(if (coberta) Modifier.clearAndSetSemantics {} else Modifier)) {
            TelaPrincipal(dic, estadoPrincipal, acoes, salvos, alternarSalvo, apagarSalvos, navegar, a11y)
        }
        // Camadas por cima da lista: entradas e janelas sobem de baixo (400 ms, --ease-drawer);
        // a imagem ampliada aparece por opacidade
        val camadas = pilha.mapIndexed { i, t -> i to t }.drop(1) + listOfNotNull(saindo)
        camadas.forEach { (i, tela) ->
            key(i) {
                val estaSaindo = saindo?.first == i && i >= pilha.size
                val visivel = remember { MutableTransitionState(semAnimacao) }
                visivel.targetState = !estaSaindo
                val ehTopo = i == pilha.lastIndex
                val dur = duracao(400)
                AnimatedVisibility(
                    visibleState = visivel,
                    enter = when {
                        semAnimacao -> EnterTransition.None
                        tela is Tela.Foto -> fadeIn(tween(duracao(250)))
                        else -> slideInVertically(tween(dur, easing = EaseDrawer)) { it }
                    },
                    exit = when {
                        semAnimacao -> ExitTransition.None
                        tela is Tela.Foto -> fadeOut(tween(duracao(250)))
                        else -> slideOutVertically(tween(dur, easing = EaseDrawer)) { it }
                    },
                ) {
                    // A camada fica com os toques que caem nela (fora dos botões, no rodapé...): sem
                    // isso o toque passava para a lista por baixo e abria, por exemplo, Ajustes na barra de abas
                    Box(
                        Modifier.fillMaxSize().bloquearToques()
                            .then(if (ehTopo) Modifier else Modifier.clearAndSetSemantics {}),
                    ) {
                        ConteudoTela(
                            tela, dic, estadoPrincipal, acoes, salvos, alternarSalvo, navegar, midias,
                            trocar = { chave -> if (i < pilha.size) pilha[i] = Tela.Detalhe(chave) },
                            fechar = voltar,
                        )
                    }
                }
                if (estaSaindo && visivel.isIdle && !visivel.currentState) {
                    LaunchedEffect(Unit) { if (saindo?.first == i) saindo = null }
                }
            }
        }
        // Avisos acima da barra de abas (lista) ou do rodapé da entrada
        val margemAvisos: Dp = when (topo) {
            Tela.Lista -> 64.dp + 16.dp
            is Tela.Detalhe -> 64.dp + 16.dp
            else -> 24.dp
        }
        CamadaAvisos(margemAvisos, Modifier.align(Alignment.BottomCenter))
    }

    // Registrados por último: o voltar fecha primeiro o player de vídeo e depois a tela de cima
    BackHandler(enabled = pilha.size > 1) { voltar() }
    BackHandler(enabled = acoes.video.value != null) { acoes.fecharVideo() }

    // Aviso de primeiro uso: uma vez, se há mídias para baixar, depois de fechar a janela de
    // informações iniciais (avisarPrimeiroUso do HTML)
    LaunchedEffect(Unit) {
        if (!midias.ativo || prefs.avisoMidiasMostrado) return@LaunchedEffect
        prefs.avisoMidiasMostrado = true
        delay(800)
        while (pilha.any { it is Tela.Info }) delay(200)
        delay(400)
        if (midias.pacotes.any { !midias.baixado(it.nome) }) { introMidias = true; midiasAberto = true }
    }
    if (midiasAberto) {
        FolhaMidias(midias, intro = introMidias) { midiasAberto = false; introMidias = false }
    }
    // Pedido de download ao abrir uma mídia de pacote ainda não baixado
    midias.pedido.value?.let { pacote -> FolhaPedido(pacote, midias) { midias.pedido.value = null } }
}

/**
 * Recebe todos os toques sem consumi-los: os filhos (botões, rolagem) continuam funcionando, mas
 * o que estiver por baixo, numa camada irmã, não recebe mais nada.
 */
private fun Modifier.bloquearToques(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope { while (true) awaitPointerEvent() }
}

@Composable
private fun ConteudoTela(
    tela: Tela,
    dic: Dicionario,
    estado: EstadoPrincipal,
    acoes: AcoesMidia,
    salvos: List<String>,
    alternarSalvo: (String) -> Unit,
    navegar: (Tela) -> Unit,
    midias: MidiasOffline,
    trocar: (String) -> Unit,
    fechar: () -> Unit,
) {
    when (tela) {
        is Tela.Detalhe -> {
            // Anterior/próxima percorrem a lista como está na tela (filtros, busca, ordem)
            val sequencia = estado.sequencia
            val e = sequencia.firstOrNull { it.chave == tela.chave }
                ?: dic.porId[tela.chave.substringBefore(SEPARADOR_INSTANCIA)]
            if (e != null) {
                TelaEntrada(e, sequencia, estado.detalhes, e.id in salvos, { alternarSalvo(e.id) }, acoes, navegar, trocar, fechar)
            }
        }
        is Tela.Foto -> TelaFoto(tela.caminho, tela.legenda, midias, fechar)
        is Tela.Info -> TelaInfo(dic.config, tela.secao, fechar) { secao -> fechar(); navegar(Tela.Info(secao)) }
        Tela.Lista, Tela.Midias -> Unit
    }
}

// ─── Imagem ampliada ───────────────────────────────────────────────────────────

/** .lightbox-overlay: imagem sobre fundo escuro, com o fechar redondo no canto. */
@Composable
private fun TelaFoto(caminho: String, legenda: String, midias: MidiasOffline, fechar: () -> Unit) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(null, caminho) {
        value = midias.uri(caminho, pedirSeFaltar = false)?.let { CarregadorImagens.carregar(context, it, 2048) }
    }
    // .lightbox-overlay: fundo rgba(12, 9, 6, 0.94), imagem com 20px de margem, até 88% da altura
    // da tela e cantos arredondados; sem legenda (ela fica só para o leitor de tela)
    val alturaMaxima = with(LocalDensity.current) { (LocalWindowInfo.current.containerSize.height * 0.88f).toDp() }
    val zoom = remember(caminho) { EstadoZoom() }
    val escopo = rememberCoroutineScope()
    val durDuploToque = duracao(300)
    Box(Modifier.fillMaxSize().background(Color(0xF00C0906))) {
        // Os gestos ficam na área inteira (não só na imagem): a pinça começa também na margem escura,
        // e com zoom a imagem pode ocupar até as barras do sistema (a margem de 20dp vale só em 1×)
        Box(
            Modifier.fillMaxSize().systemBarsPadding()
                .onSizeChanged { zoom.area = it }
                .pointerInput(zoom) {
                    detectTransformGestures { centroide, desloc, fator, _ ->
                        zoom.animacao?.cancel()
                        zoom.transformar(centroide, desloc, fator)
                    }
                }
                .pointerInput(zoom) {
                    detectTapGestures(onDoubleTap = { ponto ->
                        zoom.animacao?.cancel()
                        zoom.animacao = escopo.launch { zoom.alternar(ponto, durDuploToque) }
                    })
                },
            contentAlignment = Alignment.Center,
        ) {
            bitmap?.let {
                Box(Modifier.padding(20.dp)) {
                    Image(
                        it.asImageBitmap(), null,
                        Modifier.heightIn(max = alturaMaxima).aspectRatio(it.width.toFloat() / it.height)
                            .onSizeChanged { tamanho -> zoom.imagem = tamanho }
                            .graphicsLayer {
                                scaleX = zoom.escala; scaleY = zoom.escala
                                translationX = zoom.deslocamento.x; translationY = zoom.deslocamento.y
                                // O recorte é desenhado antes da escala: o raio dividido por ela
                                // mantém o canto do mesmo tamanho na tela com qualquer zoom
                                shape = RoundedCornerShape(Raios.normal.toPx() / zoom.escala)
                                clip = true
                            }
                            .semantics { contentDescription = legenda.ifBlank { "Imagem ampliada" } },
                        contentScale = ContentScale.Fit,
                    )
                }
            }
        }
        // .lightbox-fechar: 46px, 16px abaixo da barra de status e 18px da direita
        Box(
            Modifier.align(Alignment.TopEnd).systemBarsPadding().padding(top = 16.dp, end = 18.dp).size(46.dp)
                .tocavel(0.94f, descricao = "Fechar imagem", onClick = fechar)
                .clip(CircleShape).background(Color.White.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) { Icone(Icones.Fechar, Color.White, 22.dp) }
    }
}

/**
 * Zoom da imagem ampliada: pinça de 1× a [MAXIMA], arrastar só com zoom e toque duplo alternando
 * entre 1× e [DUPLO_TOQUE] no ponto tocado. A imagem fica centrada na área; com zoom, o deslocamento
 * é limitado para as bordas dela não entrarem na tela (ou, se ainda couber num eixo, ela fica centrada).
 */
private class EstadoZoom {
    var escala by mutableFloatStateOf(1f)
    var deslocamento by mutableStateOf(Offset.Zero)
    var area = IntSize.Zero
    var imagem = IntSize.Zero
    var animacao: Job? = null

    /** Ponto em relação ao centro da área (onde a imagem fica com deslocamento zero). */
    private fun doCentro(ponto: Offset) = ponto - Offset(area.width / 2f, area.height / 2f)

    private fun limitar(d: Offset, e: Float): Offset {
        val maxX = ((imagem.width * e - area.width) / 2f).coerceAtLeast(0f)
        val maxY = ((imagem.height * e - area.height) / 2f).coerceAtLeast(0f)
        return Offset(d.x.coerceIn(-maxX, maxX), d.y.coerceIn(-maxY, maxY))
    }

    /** O ponto da imagem sob o centroide continua sob ele depois da mudança de escala. */
    private fun ancorado(ponto: Offset, de: Float, para: Float, d: Offset): Offset {
        val c = doCentro(ponto)
        return c - (c - d) * (para / de)
    }

    fun transformar(centroide: Offset, desloc: Offset, fator: Float) {
        val nova = (escala * fator).coerceIn(1f, MAXIMA)
        // Sem zoom o arrasto não move nada: a imagem continua centrada
        val d = if (nova > 1f) ancorado(centroide, escala, nova, deslocamento) + desloc else Offset.Zero
        escala = nova
        deslocamento = limitar(d, nova)
    }

    suspend fun alternar(ponto: Offset, duracaoMs: Int) {
        val (alvoE, alvoD) =
            if (escala > 1.01f) 1f to Offset.Zero
            else DUPLO_TOQUE to limitar(ancorado(ponto, 1f, DUPLO_TOQUE, Offset.Zero), DUPLO_TOQUE)
        val e0 = escala
        val d0 = deslocamento
        if (duracaoMs == 0) { escala = alvoE; deslocamento = alvoD; return }
        animate(0f, 1f, animationSpec = tween(duracaoMs, easing = EaseOut)) { t, _ ->
            escala = e0 + (alvoE - e0) * t
            deslocamento = d0 + (alvoD - d0) * t
        }
    }

    private companion object {
        const val MAXIMA = 4f
        const val DUPLO_TOQUE = 2.5f
    }
}

// ─── Informações, citação, referências e licença ───────────────────────────────

/** Janelas globais do HTML no celular (.modal-overlay em tela cheia com .modal-texto). */
@Composable
private fun TelaInfo(c: Config, secao: SecaoInfo, fechar: () -> Unit, abrir: (SecaoInfo) -> Unit) {
    val p = LocalPaleta.current
    // .modal-conteudo usa o fundo da página; só o cabeçalho fica na cor de superfície
    Column(Modifier.fillMaxSize().background(p.fundo)) {
        CabecalhoJanela(fechar) { TituloJanela(secao.titulo) }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (secao) {
                SecaoInfo.INTRODUCAO -> {
                    Text(c.nome, color = p.texto, fontSize = 16.sp, fontWeight = FontWeight.Bold, lineHeight = 26.sp)
                    Text(buildAnnotatedString {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Autoria e colaboração: ") }
                        append(c.autor + "\n")
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Versão: ") }
                        append(c.versaoApp + " • ")
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Ano: ") }
                        append(c.ano)
                    }, color = p.texto, fontSize = 16.sp, lineHeight = 26.sp)
                    LinhaLicenca(c.licenca) { abrir(SecaoInfo.LICENCA) }
                    if (c.introducao.isNotBlank()) TextoHtml(c.introducao)
                }
                SecaoInfo.CITAR -> {
                    Text(
                        "Para referenciar este dicionário em trabalhos acadêmicos, utilize o seguinte formato:",
                        color = p.texto, fontSize = 16.sp, lineHeight = 26.sp,
                    )
                    Box(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(Raios.pequeno)).background(p.superficie2)
                            .border(1.dp, p.borda, RoundedCornerShape(Raios.pequeno)).padding(16.dp),
                    ) {
                        if (c.citacaoHtml.isNotBlank()) {
                            TextoHtml(c.citacaoHtml, tamanho = 14f, monoespacado = true)
                        } else {
                            Text(c.citacao, color = p.texto, fontSize = 14.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
                SecaoInfo.REFERENCIAS -> {
                    if (c.referenciasHtml.isNotBlank()) {
                        TextoHtml(c.referenciasHtml, entrelinha = 1.5f, margem = 16.dp)
                    } else {
                        c.referencias.filter { it.isNotBlank() }.forEach {
                            Text(textoFormatado(it), color = p.texto, fontSize = 16.sp, lineHeight = 24.sp)
                        }
                    }
                }
                SecaoInfo.LICENCA -> ConteudoLicenca(c.licenca)
            }
        }
    }
}

/** "Licença:" na janela de informações: o link (ou "ver os termos de uso", que abre a licença). */
@Composable
private fun LinhaLicenca(l: Licenca, abrirLicenca: () -> Unit) {
    if (!l.existe) return
    val p = LocalPaleta.current
    val estilo = TextLinkStyles(SpanStyle(color = p.primaria))
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Licença: ") }
            if (l.modo == "link" && l.url.isNotBlank()) {
                withLink(LinkAnnotation.Url(l.url, estilo)) { append(l.rotulo.ifBlank { l.url }) }
            } else {
                withLink(LinkAnnotation.Clickable("licenca", estilo) { abrirLicenca() }) { append("ver os termos de uso") }
            }
        },
        color = p.texto, fontSize = 16.sp, lineHeight = 26.sp,
    )
}

/** Corpo do modal-licenca: texto integral em parágrafos, ou a etiqueta, o nome e o link. */
@Composable
private fun ConteudoLicenca(l: Licenca) {
    val p = LocalPaleta.current
    if (l.modo == "link" && l.url.isNotBlank()) {
        if (l.rotulo.isNotBlank()) {
            Text(
                l.rotulo, color = p.texto, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.28.sp,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(p.primariaClara)
                    .border(1.dp, p.bordaForte, RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 2.dp),
            )
        }
        if (l.nome.isNotBlank()) Text(l.nome, color = p.texto, fontSize = 16.sp, lineHeight = 26.sp)
        Text(
            buildAnnotatedString {
                withLink(LinkAnnotation.Url(l.url, TextLinkStyles(SpanStyle(color = p.primaria)))) { append(l.url) }
            },
            fontSize = 16.sp, lineHeight = 26.sp,
        )
    } else {
        l.texto.split(Regex("\\r?\\n\\r?\\n")).map { it.trim() }.filter { it.isNotEmpty() }.forEach {
            Text(it, color = p.texto, fontSize = 16.sp, lineHeight = 26.sp)
        }
    }
}

/**
 * HTML da introdução, citação e referências (negrito, itálico, parágrafos, listas, links e
 * tabelas). O Html do Android não conhece <table>: o texto entre as tabelas vai para um TextView
 * ([TrechoHtml]) e cada tabela é desenhada no Compose ([TabelaHtml]).
 * @param entrelinha line-height (1.65 da .modal-texto; 1.5 no .referencia-item)
 * @param margem margem de baixo dos parágrafos e listas (12px; 16px no .referencia-item)
 */
@Composable
private fun TextoHtml(html: String, tamanho: Float = 16f, monoespacado: Boolean = false, entrelinha: Float = 1.65f, margem: Dp = 12.dp) {
    val trechos = remember(html) { dividirTabelas(html) }
    if (trechos.size == 1 && trechos[0] is TrechoTexto) {
        TrechoHtml((trechos[0] as TrechoTexto).html, tamanho, monoespacado, entrelinha, margem)
        return
    }
    Column(Modifier.fillMaxWidth()) {
        trechos.forEachIndexed { i, t ->
            // .modal-texto table { margin: 12px auto }: a margem se funde com a do bloco vizinho
            // (12px dos parágrafos; 20px em cima dos títulos)
            if (i > 0) Spacer(Modifier.height(if (t is TrechoTexto && t.comecaComTitulo) 20.dp else 12.dp))
            when (t) {
                is TrechoTexto -> TrechoHtml(t.html, tamanho, monoespacado, entrelinha, margem)
                is TrechoTabela -> TabelaHtml(t.linhas)
            }
        }
    }
}

@Composable
private fun TrechoHtml(html: String, tamanho: Float, monoespacado: Boolean, entrelinha: Float, margem: Dp) {
    val cor = LocalPaleta.current.texto.toArgb()
    val link = LocalPaleta.current.primaria.toArgb()
    // TextView fora do Compose: tamanho e espaçamento seguem o painel de acessibilidade
    val px = with(LocalDensity.current) { tamanho.sp.toPx() }
    val espacamento = LocalEspacamento.current
    // Listas com o recuo do HTML (.modal-texto ul: margin-left 22px, marcador fora do texto)
    val recuo = with(LocalDensity.current) { 22.dp.roundToPx() }
    val margemBloco = with(LocalDensity.current) { margem.roundToPx() }
    // Títulos: margin 20px em cima e 8px embaixo (.modal-texto h1–h6)
    val margemTopoTitulo = with(LocalDensity.current) { 20.dp.roundToPx() }
    val margemBaixoTitulo = with(LocalDensity.current) { 8.dp.roundToPx() }
    val corSecundaria = LocalPaleta.current.textoSecundario.toArgb()
    AndroidView(
        factory = { TextView(it).apply { movementMethod = android.text.method.LinkMovementMethod.getInstance() } },
        update = {
            it.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, px)
            // line-height do CSS (1.65 da .modal-texto) é proporcional ao tamanho da fonte; o
            // multiplicador do TextView incidiria sobre a altura natural da fonte (~1.17) e
            // deixaria as linhas bem mais afastadas que no HTML
            // Os títulos (h1–h3) são maiores que o texto, então a entrelinha é aplicada linha a
            // linha, proporcional à maior fonte de cada uma (LinhasHtml)
            it.setLineSpacing(0f, 1f)
            it.includeFontPadding = false
            it.letterSpacing = if (espacamento) 0.03f else 0f
            it.typeface = if (monoespacado) android.graphics.Typeface.MONOSPACE else android.graphics.Typeface.DEFAULT
            it.setTextColor(cor)
            it.setLinkTextColor(link)
            // Margens de bloco: p, ul e ol têm 12px embaixo (e as listas em cima); os títulos, 20px
            // em cima e 8px embaixo. Marcadores vazios registram onde cada bloco termina (com a
            // margem de baixo) e onde cada título começa
            val fimBlocos = sortedMapOf<Int, Int>()
            fun fimBloco(pos: Int, m: Int) { fimBlocos[pos] = maxOf(fimBlocos[pos] ?: 0, m) }
            val inicioTitulos = mutableSetOf<Int>()
            val fonte = html
                .replace(Regex("(</(p|ul|ol)>)", RegexOption.IGNORE_CASE), "$1<espbloco></espbloco>")
                .replace(Regex("(<(ul|ol)[\\s>])", RegexOption.IGNORE_CASE), "<espbloco></espbloco>$1")
                .replace(Regex("(<h[1-6]\\b[^>]*>)", RegexOption.IGNORE_CASE), "$1<initit></initit>")
                .replace(Regex("(</h[1-6]>)", RegexOption.IGNORE_CASE), "$1<fimtit></fimtit>")
                // <code> em fonte monoespaçada, como no navegador (o Html do Android só conhece <tt>)
                .replace(Regex("<(/?)code\\b[^>]*>", RegexOption.IGNORE_CASE), "<$1tt>")
            val marcador = Html.TagHandler { abrindo, tag, saida, _ ->
                if (abrindo && tag.equals("espbloco", ignoreCase = true)) fimBloco(saida.length, margemBloco)
                if (abrindo && tag.equals("fimtit", ignoreCase = true)) fimBloco(saida.length, margemBaixoTitulo)
                if (abrindo && tag.equals("initit", ignoreCase = true)) inicioTitulos += saida.length
            }
            val texto = SpannableStringBuilder(HtmlCompat.fromHtml(fonte, HtmlCompat.FROM_HTML_MODE_COMPACT, null, marcador).trimEnd())
            // Tamanhos dos títulos como os da .modal-texto do HTML (h1 1.125rem, h2 1.0625rem,
            // h3 1rem, h4–h6 0.9375rem), no lugar dos do Android (1.5, 1.4, 1.3...); h5 e h6 na
            // cor secundária
            val tamanhosTitulo = mapOf(1.5f to 1.125f, 1.4f to 1.0625f, 1.3f to 1f, 1.2f to 0.9375f, 1.1f to 0.9375f, 1f to 0.9375f)
            texto.getSpans(0, texto.length, RelativeSizeSpan::class.java).forEach { r ->
                val novo = tamanhosTitulo[r.sizeChange] ?: return@forEach
                val ini = texto.getSpanStart(r); val fim = texto.getSpanEnd(r); val flags = texto.getSpanFlags(r)
                texto.removeSpan(r)
                texto.setSpan(RelativeSizeSpan(novo), ini, fim, flags)
                if (r.sizeChange <= 1.1f) texto.setSpan(android.text.style.ForegroundColorSpan(corSecundaria), ini, fim, flags)
            }
            // blockquote sem barra nem recuo: o reset * { margin: 0 } tira a margem do navegador
            texto.getSpans(0, texto.length, android.text.style.QuoteSpan::class.java).forEach { q -> texto.removeSpan(q) }
            val metricas = android.graphics.Paint().apply { textSize = px; typeface = it.typeface }.fontMetrics
            texto.setSpan(
                LinhasHtml(
                    px, metricas.ascent / px, metricas.descent / px,
                    if (espacamento) 1.85f else entrelinha,
                    fimBlocos.filterKeys { f -> f in 1 until texto.length }.toSortedMap(),
                    // Título logo no início do texto fica sem margem de cima (> :first-child)
                    inicioTitulos.filter { t -> t in 1 until texto.length }.toSet(), margemTopoTitulo,
                ),
                0, texto.length, Spanned.SPAN_INCLUSIVE_INCLUSIVE,
            )
            // Links sem sublinhado (a { text-decoration: none })
            texto.getSpans(0, texto.length, android.text.style.URLSpan::class.java).forEach { u ->
                val ini = texto.getSpanStart(u); val fim = texto.getSpanEnd(u); val flags = texto.getSpanFlags(u)
                texto.removeSpan(u)
                texto.setSpan(LinkSemSublinhado(u.url), ini, fim, flags)
            }
            texto.getSpans(0, texto.length, BulletSpan::class.java).forEach { b ->
                val ini = texto.getSpanStart(b); val fim = texto.getSpanEnd(b); val flags = texto.getSpanFlags(b)
                texto.removeSpan(b)
                texto.setSpan(MarcadorLista(recuo, px * 0.16f), ini, fim, flags)
            }
            it.text = texto
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

private val RE_TABELA = Regex("<table\\b[^>]*>(.*?)</table>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val RE_LINHA_TABELA = Regex("<tr\\b[^>]*>(.*?)</tr>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val RE_CELULA = Regex("<(th|td)\\b([^>]*)>(.*?)</\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val RE_ALINHAMENTO = Regex("(?:\\balign\\s*=\\s*[\"']?|text-align\\s*:\\s*)(left|center|right)", RegexOption.IGNORE_CASE)
private val RE_INICIO_TITULO = Regex("^\\s*<h[1-6]\\b", RegexOption.IGNORE_CASE)

private sealed interface Trecho
private class TrechoTexto(val html: String) : Trecho {
    /** O título ganha 20px em cima também logo depois de uma tabela (margens fundidas do CSS). */
    val comecaComTitulo = RE_INICIO_TITULO.containsMatchIn(html)
}
private class TrechoTabela(val linhas: List<List<CelulaTabela>>) : Trecho
private class CelulaTabela(val html: String, val cabecalho: Boolean, val alinhamento: TextAlign)

/** Separa o HTML em trechos de texto e tabelas (<tr> de <thead> e <tbody>, na ordem). */
private fun dividirTabelas(html: String): List<Trecho> {
    val trechos = mutableListOf<Trecho>()
    var pos = 0
    fun texto(ate: Int) {
        val t = html.substring(pos, ate).trim()
        if (t.isNotEmpty()) trechos += TrechoTexto(t)
    }
    RE_TABELA.findAll(html).forEach { tabela ->
        texto(tabela.range.first)
        val linhas = RE_LINHA_TABELA.findAll(tabela.groupValues[1]).map { tr ->
            RE_CELULA.findAll(tr.groupValues[1]).map { c ->
                // th/td[align]: o marked escreve align="center|right" conforme o Markdown (:-:, --:)
                val alinhamento = when (RE_ALINHAMENTO.find(c.groupValues[2])?.groupValues?.get(1)?.lowercase()) {
                    "center" -> TextAlign.Center
                    "right" -> TextAlign.Right
                    else -> TextAlign.Left
                }
                CelulaTabela(c.groupValues[3].trim(), c.groupValues[1].equals("th", ignoreCase = true), alinhamento)
            }.toList()
        }.filter { it.isNotEmpty() }.toList()
        if (linhas.isNotEmpty()) trechos += TrechoTabela(linhas)
        pos = tabela.range.last + 1
    }
    texto(html.length)
    return trechos.ifEmpty { listOf(TrechoTexto(html)) }
}

/** Larguras das colunas e alturas das linhas da última medição, para desenhar fundos e bordas. */
private class GeometriaTabela {
    var colunas by mutableStateOf(IntArray(0))
    var linhas by mutableStateOf(IntArray(0))
    var borda by mutableIntStateOf(1)
}

/**
 * .modal-texto table: bordas de 1px (--cor-borda-forte) em todas as células, cabeçalho em negrito
 * sobre --cor-superficie-2, células com 8px × 12px de respiro, alinhadas em cima e com o
 * alinhamento de cada coluna; texto em 0.9375rem com line-height 1.45. A tabela fica centralizada
 * com a largura do conteúdo; se não couber, as colunas encolhem como no layout automático do
 * navegador (cada uma entre a largura da palavra mais longa e a do texto inteiro) e, se nem
 * assim couber, a tabela rola na horizontal.
 */
@Composable
private fun TabelaHtml(linhas: List<List<CelulaTabela>>) {
    val p = LocalPaleta.current
    val espacamento = LocalEspacamento.current
    val colunas = linhas.maxOf { it.size }
    val estilo = TextStyle(
        color = p.texto, fontSize = 15.sp, lineHeight = (15f * 1.45f).sp, fontFamily = FontFamily.Default,
        letterSpacing = if (espacamento) 0.03.em else 0.em,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )
    val links = TextLinkStyles(SpanStyle(color = p.primaria))
    val textos = remember(linhas, links) {
        linhas.map { linha -> linha.map { AnnotatedString.fromHtml(it.html, linkStyles = links) } }
    }
    val geometria = remember { GeometriaTabela() }
    val corBorda = p.bordaForte
    val fundoCabecalho = p.superficie2
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        val disponivel = constraints.maxWidth
        Layout(
            content = {
                linhas.forEachIndexed { l, linha ->
                    for (c in 0 until colunas) {
                        val celula = linha.getOrNull(c)
                        Text(
                            textos[l].getOrNull(c) ?: AnnotatedString(""),
                            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            style = estilo.copy(
                                fontWeight = if (celula?.cabecalho == true) FontWeight.Bold else null,
                                textAlign = celula?.alinhamento ?: TextAlign.Left,
                            ),
                        )
                    }
                }
            },
            modifier = Modifier.widthIn(max = maxWidth).horizontalScroll(rememberScrollState())
                .drawBehind {
                    val g = geometria
                    if (g.colunas.size != colunas || g.linhas.size != linhas.size) return@drawBehind
                    val b = g.borda.toFloat()
                    // Fundo das células de cabeçalho (th), por baixo das bordas
                    var y = b
                    linhas.forEachIndexed { l, linha ->
                        var x = b
                        for (c in 0 until colunas) {
                            if (linha.getOrNull(c)?.cabecalho == true) {
                                drawRect(fundoCabecalho, Offset(x, y), Size(g.colunas[c].toFloat(), g.linhas[l].toFloat()))
                            }
                            x += g.colunas[c] + b
                        }
                        y += g.linhas[l] + b
                    }
                    // border-collapse: uma linha de 1px entre células vizinhas e em volta
                    var yLinha = 0f
                    drawRect(corBorda, Offset(0f, 0f), Size(size.width, b))
                    g.linhas.forEach { h -> yLinha += h + b; drawRect(corBorda, Offset(0f, yLinha), Size(size.width, b)) }
                    var xColuna = 0f
                    drawRect(corBorda, Offset(0f, 0f), Size(b, size.height))
                    g.colunas.forEach { w -> xColuna += w + b; drawRect(corBorda, Offset(xColuna, 0f), Size(b, size.height)) }
                },
        ) { medidas, _ ->
            val b = 1.dp.roundToPx().coerceAtLeast(1)
            val n = colunas
            val minimas = IntArray(n)
            val maximas = IntArray(n)
            medidas.forEachIndexed { i, m ->
                val c = i % n
                minimas[c] = maxOf(minimas[c], m.minIntrinsicWidth(Constraints.Infinity))
                maximas[c] = maxOf(maximas[c], m.maxIntrinsicWidth(Constraints.Infinity))
            }
            val util = disponivel - b * (n + 1)
            val somaMin = minimas.sum()
            val somaMax = maximas.sum()
            val larguras = when {
                somaMax <= util -> maximas
                somaMin >= util -> minimas
                // A sobra vai para as colunas na proporção do quanto cada uma ainda quer crescer
                else -> IntArray(n) { c ->
                    minimas[c] + ((maximas[c] - minimas[c]).toLong() * (util - somaMin) / (somaMax - somaMin)).toInt()
                }
            }
            val colocaveis = medidas.mapIndexed { i, m -> m.measure(Constraints.fixedWidth(larguras[i % n])) }
            val alturas = IntArray(linhas.size) { l -> (0 until n).maxOf { c -> colocaveis[l * n + c].height } }
            geometria.colunas = larguras
            geometria.linhas = alturas
            geometria.borda = b
            layout(larguras.sum() + b * (n + 1), alturas.sum() + b * (linhas.size + 1)) {
                var y = b
                for (l in linhas.indices) {
                    var x = b
                    for (c in 0 until n) {
                        colocaveis[l * n + c].place(x, y)
                        x += larguras[c] + b
                    }
                    y += alturas[l] + b
                }
            }
        }
    }
}

/**
 * Altura de cada linha como no CSS: line-height proporcional à maior fonte da linha (títulos são
 * maiores), com a sobra dividida em cima e embaixo, e a margem de baixo na linha onde um bloco
 * termina. A altura sai do tamanho da fonte, não das métricas que chegam do StaticLayout, que
 * variam de linha para linha com as fontes de reserva (acentos, símbolos).
 * @param ascentEm ascent da fonte do texto por unidade de tamanho (negativo)
 * @param fimBlocos posições logo depois do último caractere de cada bloco → margem de baixo (px)
 * @param inicioTitulos posições do primeiro caractere de cada título, que ganha [margemTopo]
 *   em cima; como no CSS, ela se funde com a margem de baixo do bloco anterior (vale a maior)
 */
private class LinhasHtml(
    private val px: Float, private val ascentEm: Float, private val descentEm: Float,
    private val entrelinha: Float, private val fimBlocos: java.util.SortedMap<Int, Int>,
    private val inicioTitulos: Set<Int>, private val margemTopo: Int,
) : LineHeightSpan {
    override fun chooseHeight(text: CharSequence, start: Int, end: Int, spanstartv: Int, lineHeight: Int, fm: Paint.FontMetricsInt) {
        val escala = (text as? Spanned)?.getSpans(start, end, RelativeSizeSpan::class.java)
            ?.maxOfOrNull { it.sizeChange }?.coerceAtLeast(1f) ?: 1f
        val tamanho = px * escala
        val ascent = -ascentEm * tamanho
        val descent = descentEm * tamanho
        val meia = (tamanho * entrelinha - ascent - descent) / 2f
        // Margem de cima do título, descontada a de baixo que a linha anterior já recebeu
        val topo = if (start in inicioTitulos) {
            val anterior = fimBlocos.subMap(maxOf(start - 1, 0), start + 1).values.maxOrNull() ?: 0
            (margemTopo - anterior).coerceAtLeast(0)
        } else 0
        fm.ascent = -(ascent + meia).roundToInt() - topo; fm.top = fm.ascent
        val margemBaixo = fimBlocos.subMap(start + 1, end + 1).values.maxOrNull() ?: 0
        fm.descent = (descent + meia).roundToInt() + margemBaixo; fm.bottom = fm.descent
    }
}

private class LinkSemSublinhado(url: String) : android.text.style.URLSpan(url) {
    override fun updateDrawState(ds: android.text.TextPaint) {
        super.updateDrawState(ds)
        ds.isUnderlineText = false
    }
}

/** Marcador "disc" de lista do HTML: bolinha centrada no recuo, na altura do meio das minúsculas. */
private class MarcadorLista(private val recuo: Int, private val raio: Float) : LeadingMarginSpan {
    override fun getLeadingMargin(first: Boolean) = recuo
    override fun drawLeadingMargin(
        c: Canvas, paint: Paint, x: Int, dir: Int, top: Int, baseline: Int, bottom: Int,
        text: CharSequence, start: Int, end: Int, first: Boolean, layout: Layout?,
    ) {
        if ((text as? Spanned)?.getSpanStart(this) != start) return
        val estilo = paint.style
        paint.style = Paint.Style.FILL
        c.drawCircle(x + dir * (recuo / 2f), baseline - paint.textSize * 0.3f, raio, paint)
        paint.style = estilo
    }
}

// ─── Mídias offline ────────────────────────────────────────────────────────────

/**
 * Painel "Mídias offline" (#modal-midias-offline, como o painel de acessibilidade): resumo,
 * pacotes com estado e barra de progresso, "Remover tudo" (dois toques) e "Baixar tudo". Na
 * primeira vez ([intro]) explica as mídias e o botão secundário vira "Depois".
 */
@Composable
private fun FolhaMidias(midias: MidiasOffline, intro: Boolean, fechar: () -> Unit) {
    val p = LocalPaleta.current
    LaunchedEffect(Unit) { midias.atualizar() }
    var confirmarRemocao by remember { mutableStateOf(false) }
    LaunchedEffect(confirmarRemocao) {
        if (confirmarRemocao) { delay(4000); confirmarRemocao = false }
    }
    Folha("Mídias offline", fechar, descricaoFechar = "Fechar mídias offline") { fecharAnimado ->
        val prontos = midias.pacotes.filter { midias.baixado(it.nome) }
        val faltam = midias.pacotes.filter { !midias.baixado(it.nome) && !midias.emAndamento(it.nome) }
        val total = midias.pacotes.sumOf { it.tamanho }
        if (intro) {
            Text(
                "Este dicionário tem ${MidiasOffline.formatarBytes(total)} de mídias que não vêm com a instalação. " +
                    "Baixe agora para usar sem internet, ou depois, em Ajustes › Mídias offline.",
                color = p.texto, fontSize = 14.sp, lineHeight = 21.sp,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(Raios.pequeno)).background(p.primariaClara)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            )
        }
        Text(
            "${MidiasOffline.formatarBytes(prontos.sumOf { it.tamanho })} de ${MidiasOffline.formatarBytes(total)} " +
                "baixados (${prontos.size} de ${midias.pacotes.size} pacotes).",
            color = p.textoSecundario, fontSize = 14.sp,
        )
        Column {
            midias.pacotes.forEachIndexed { i, pacote -> LinhaPacote(pacote, midias, ultimo = i == midias.pacotes.lastIndex) }
        }
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (intro) {
                Botao("Depois", EstiloBotao.CONTORNO, Modifier.weight(1f).fillMaxHeight()) { fecharAnimado {} }
            } else {
                Botao(
                    if (confirmarRemocao) "Confirmar remoção" else "Remover tudo", EstiloBotao.CONTORNO, Modifier.weight(1f).fillMaxHeight(),
                    habilitado = prontos.isNotEmpty(),
                ) {
                    // Dois toques: o primeiro só pede confirmação
                    if (!confirmarRemocao) confirmarRemocao = true
                    else { confirmarRemocao = false; midias.removerTudo() }
                }
            }
            Botao(
                if (faltam.isEmpty()) "Baixar tudo" else "Baixar tudo (${MidiasOffline.formatarBytes(faltam.sumOf { it.tamanho })})",
                EstiloBotao.PRIMARIO, Modifier.weight(1f).fillMaxHeight(), habilitado = faltam.isNotEmpty(),
            ) {
                midias.baixarTudo()
                if (intro) fecharAnimado {}
            }
        }
    }
}

@Composable
private fun LinhaPacote(pacote: PacoteMidia, midias: MidiasOffline, ultimo: Boolean) {
    val p = LocalPaleta.current
    val e = midias.estados[pacote.nome]
    val pct = if (e != null && e.total > 0) (e.baixado * 100 / e.total).toInt() else 0
    val (estado, erro) = when (e?.status) {
        null -> "Verificando…" to false
        AssetPackStatus.COMPLETED -> "Baixado" to false
        AssetPackStatus.PENDING -> "Na fila…" to false
        AssetPackStatus.DOWNLOADING -> "Baixando… $pct% de ${MidiasOffline.formatarBytes(if (e.total > 0) e.total else pacote.tamanho)}" to false
        AssetPackStatus.TRANSFERRING -> "Instalando…" to false
        AssetPackStatus.WAITING_FOR_WIFI -> "Aguardando Wi-Fi" to false
        AssetPackStatus.REQUIRES_USER_CONFIRMATION -> "Aguardando sua confirmação" to false
        AssetPackStatus.FAILED -> MidiasOffline.mensagemErro(e.erro) to true
        AssetPackStatus.CANCELED -> "Cancelado" to false
        else -> "Não baixado" to false
    }
    Row(
        Modifier.fillMaxWidth().then(
            if (ultimo) Modifier else Modifier.drawBehindLinha(p.borda),
        ).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("${pacote.rotulo} · ${MidiasOffline.formatarBytes(pacote.tamanho)}", color = p.texto, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(estado, color = if (erro) p.perigo else p.textoSecundario, fontSize = 12.sp)
            if (midias.emAndamento(pacote.nome)) {
                val fracao = if (e?.status == AssetPackStatus.TRANSFERRING) 1f else pct / 100f
                Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)).background(p.borda)) {
                    Box(Modifier.fillMaxWidth(fracao).height(4.dp).background(p.primaria))
                }
            }
        }
        when {
            midias.baixado(pacote.nome) -> Botao("Remover", EstiloBotao.CONTORNO, descricao = "Remover ${pacote.rotulo}") { midias.remover(pacote.nome) }
            midias.emAndamento(pacote.nome) -> Botao("Cancelar", EstiloBotao.CONTORNO, descricao = "Cancelar download de ${pacote.rotulo}") { midias.cancelar(pacote.nome) }
            else -> Botao("Baixar", EstiloBotao.SUAVE, descricao = "Baixar ${pacote.rotulo}") { midias.baixar(listOf(pacote.nome)) }
        }
    }
}

private fun Modifier.drawBehindLinha(cor: Color): Modifier = this.then(
    Modifier.drawBehind { drawLine(cor, androidx.compose.ui.geometry.Offset(0f, size.height), androidx.compose.ui.geometry.Offset(size.width, size.height), 1.dp.toPx()) },
)

/** #modal-midia-pacote: a mídia tocada é de um pacote ainda não baixado. */
@Composable
private fun FolhaPedido(pacote: PacoteMidia, midias: MidiasOffline, fechar: () -> Unit) {
    val p = LocalPaleta.current
    val faltam = midias.pacotes.filter { !midias.baixado(it.nome) }
    Folha("Mídia não baixada", fechar) { fecharAnimado ->
        Text(
            "Esta mídia faz parte do pacote \"${pacote.rotulo}\" (${MidiasOffline.formatarBytes(pacote.tamanho)}), que ainda não foi baixado. Baixar agora?",
            color = p.texto, fontSize = 16.sp, lineHeight = 24.sp,
        )
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Botao("Agora não", EstiloBotao.CONTORNO, Modifier.weight(1f).fillMaxHeight()) { fecharAnimado {} }
            Botao("Baixar", EstiloBotao.PRIMARIO, Modifier.weight(1f).fillMaxHeight()) { fecharAnimado { midias.baixar(listOf(pacote.nome)) } }
        }
        if (faltam.size > 1) {
            Botao("Baixar todas as mídias (${MidiasOffline.formatarBytes(faltam.sumOf { it.tamanho })})", EstiloBotao.SUAVE, Modifier.fillMaxWidth()) {
                fecharAnimado { midias.baixarTudo() }
            }
        }
    }
}
