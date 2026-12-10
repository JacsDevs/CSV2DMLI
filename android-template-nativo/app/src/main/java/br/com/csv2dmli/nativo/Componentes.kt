@file:OptIn(ExperimentalMaterial3Api::class)

package br.com.csv2dmli.nativo

import android.view.View
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Peças de interface do template HTML (config/templates/html-cards/template.html), com os
// mesmos tamanhos, cores e raios do CSS, usadas por todas as telas.

/** Curvas do CSS: --ease-out (toques, flutuantes) e --ease-drawer (gavetas e janelas, 400 ms). */
val EaseOut = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
val EaseDrawer = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)
/** cubic-bezier(0.4, 0, 0.2, 1) da barra superior que some ao rolar (250 ms). */
val EaseBarra = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

/** Duração das animações: zero com "Reduzir animações" (html.a11y-sem-animacao). */
@Composable
fun duracao(ms: Int): Int = if (LocalSemAnimacao.current) 0 else ms

/**
 * Escala, opacidade e giro sempre numa camada (graphicsLayer). Os Modifier.scale/alpha/rotate do
 * Compose tiram a camada quando o valor volta ao neutro (1 ou 0°): no meio de uma animação a
 * cadeia de modificadores muda de forma, e o fundo e a borda desenhados antes da camada deixavam
 * de ser redesenhados (pílulas "sumindo" depois do toque até a tela ser recomposta).
 */
fun Modifier.opacidade(valor: Float): Modifier = graphicsLayer { alpha = valor }
fun Modifier.girar(graus: Float): Modifier = graphicsLayer { rotationZ = graus }

/**
 * Retorno ao toque dos controles do HTML (transform: scale(...) em :active, 160ms ease-out).
 * A escala só vale para o que é desenhado depois dela na cadeia: este modificador (ou [tocavel])
 * vem antes de clip, background, border e shadow, senão só o ícone encolhe.
 *
 * O afundar termina antes de voltar: num toque rápido (ou dentro de uma lista rolável, onde o
 * Compose só avisa o toque ao soltar) o "pressionado" duraria um quadro e não se veria nada.
 */
@Composable
fun Modifier.aoPressionar(interacao: MutableInteractionSource, escala: Float): Modifier {
    val valor = remember { Animatable(1f) }
    val descer = duracao(100)
    val subir = duracao(160)
    LaunchedEffect(interacao, escala, descer, subir) {
        var descida: Job? = null
        interacao.interactions.collect { i ->
            when (i) {
                is PressInteraction.Press -> descida = launch { valor.animateTo(escala, tween(descer, easing = EaseOut)) }
                is PressInteraction.Release, is PressInteraction.Cancel -> {
                    val anterior = descida
                    launch { anterior?.join(); valor.animateTo(1f, tween(subir, easing = EaseOut)) }
                }
            }
        }
    }
    // Lido só na fase de desenho: a animação não recompõe o botão a cada quadro
    return graphicsLayer { scaleX = valor.value; scaleY = valor.value }
}

/**
 * Toque com o retorno do HTML: sem o destaque nativo (tap-highlight desligado) e com a escala
 * de :active. [escala] 0.94 nos botões redondos, 0.97 nas pílulas, 0.99 nos cards.
 */
@Composable
fun Modifier.tocavel(
    escala: Float = 0.97f, role: Role = Role.Button, habilitado: Boolean = true, descricao: String? = null, onClick: () -> Unit,
): Modifier {
    val interacao = remember { MutableInteractionSource() }
    return this
        .aoPressionar(interacao, escala)
        .then(if (descricao != null) Modifier.semantics { contentDescription = descricao } else Modifier)
        .clickable(interacao, indication = null, enabled = habilitado, role = role, onClick = onClick)
}

// ─── Texto ─────────────────────────────────────────────────────────────────────

/**
 * Valores do CSV com formatação simples (<b>, <i>, <em>, <strong>, <u>, <sup>, <sub>, <small>,
 * <br>) e entidades (&nbsp;), que o HTML deixa valer (valorParaTemplate). Sem marcação, o texto
 * fica como está.
 */
fun textoFormatado(s: String): AnnotatedString =
    if ('<' in s || '&' in s) AnnotatedString.fromHtml(s.replace("\n", "<br>")) else AnnotatedString(s)

/** HTML com links (introdução, citação, referências, licença), na cor primária. */
fun htmlComLinks(s: String, corLink: Color): AnnotatedString =
    AnnotatedString.fromHtml(s, linkStyles = TextLinkStyles(SpanStyle(color = corLink, fontWeight = FontWeight.SemiBold)))

// ─── Botões ────────────────────────────────────────────────────────────────────

enum class EstiloBotao { PRIMARIO, CONTORNO, SUAVE, PERIGO }

/** .btn (pílula, 14px, peso 600, altura mínima 44) nas variantes primário, contorno e suave. */
@Composable
fun Botao(
    texto: String, estilo: EstiloBotao, modifier: Modifier = Modifier, habilitado: Boolean = true,
    descricao: String? = null, onClick: () -> Unit,
) {
    val p = LocalPaleta.current
    val forma = RoundedCornerShape(50)
    val (fundo, cor, borda) = when (estilo) {
        EstiloBotao.PRIMARIO -> Triple(p.primaria, p.contraste, Color.Transparent)
        EstiloBotao.CONTORNO -> Triple(Color.Transparent, p.texto, p.bordaForte)
        EstiloBotao.SUAVE -> Triple(p.primariaClara, p.primaria, Color.Transparent)
        EstiloBotao.PERIGO -> Triple(Color.Transparent, p.perigo, p.perigo)
    }
    Box(
        modifier.opacidade(if (habilitado) 1f else 0.5f).heightIn(min = 44.dp)
            .tocavel(if (estilo == EstiloBotao.PRIMARIO) 0.98f else 0.97f, habilitado = habilitado, descricao = descricao, onClick = onClick)
            .clip(forma).background(fundo).border(1.dp, borda, forma)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(texto, color = cor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 2)
    }
}

/** .btn-icone: 44 px, redondo, ícone na cor secundária (fechar das janelas e painéis). */
@Composable
fun BotaoIcone(desenho: DesenhoIcone, descricao: String, cor: Color = LocalPaleta.current.textoSecundario, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).tocavel(0.94f, descricao = descricao, onClick = onClick).clip(CircleShape),
        contentAlignment = Alignment.Center,
    ) { Icone(desenho, cor, 22.dp) }
}

/**
 * Botão redondo de 44 px das janelas (.modal-fechar, .modal-nav-btn, .modal-bookmark-btn,
 * .item-bookmark-btn): superfície 2 com borda; [ativo] na cor de acento.
 */
@Composable
fun BotaoJanela(
    desenho: DesenhoIcone, descricao: String, ativo: Boolean = false, habilitado: Boolean = true, tamanhoIcone: Dp = 22.dp,
    modifier: Modifier = Modifier, onClick: () -> Unit,
) {
    val p = LocalPaleta.current
    Box(
        modifier.size(44.dp).opacidade(if (habilitado) 1f else 0.35f)
            .tocavel(0.94f, habilitado = habilitado, descricao = descricao, onClick = onClick)
            .clip(CircleShape).background(if (ativo) p.acento else p.superficie2)
            .border(1.dp, if (ativo) Color.Transparent else p.borda, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icone(desenho, if (ativo) p.acentoContraste else p.textoSecundario, tamanhoIcone)
    }
}

/** Pílula .tag (classe gramatical): 12px, peso 600, tinta clara da primária. */
@Composable
fun Etiqueta(texto: String, modifier: Modifier = Modifier, borda: Boolean = false) {
    val p = LocalPaleta.current
    val forma = RoundedCornerShape(50)
    Text(
        texto, color = p.primaria, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.2.sp, lineHeight = 1.55.em,
        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        modifier = modifier.clip(forma).background(p.primariaClara)
            .then(if (borda) Modifier.border(1.dp, p.borda, forma) else Modifier)
            .padding(horizontal = 12.dp, vertical = 3.dp),
    )
}

// ─── Painéis ───────────────────────────────────────────────────────────────────

/** .sheet-label: rótulo de grupo (14px, peso 600, cor secundária). */
@Composable
fun RotuloGrupo(texto: String, modifier: Modifier = Modifier) {
    Text(
        texto, color = LocalPaleta.current.textoSecundario, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 1.55.em,
        modifier = modifier.semantics { heading() },
    )
}

/** .linha-sheet: linha do painel Ajustes (superfície, borda, raio 12, 16px peso 600, mínimo 52). */
@Composable
fun LinhaSheet(
    modifier: Modifier = Modifier, papel: Role = Role.Button, descricao: String? = null, onClick: () -> Unit,
    conteudo: @Composable RowScope.() -> Unit,
) {
    val p = LocalPaleta.current
    val forma = RoundedCornerShape(Raios.normal)
    val interacao = remember { MutableInteractionSource() }
    val pressionado by interacao.collectIsPressedAsState()
    Row(
        modifier.fillMaxWidth().heightIn(min = 52.dp).clip(forma)
            .background(if (pressionado) p.superficie2 else p.superficie).border(1.dp, p.borda, forma)
            .then(if (descricao != null) Modifier.semantics { contentDescription = descricao } else Modifier)
            .clickable(interacao, indication = null, role = papel, onClick = onClick)
            // padding 14px 16px do .linha-sheet mais a borda de 1px, que no HTML fica fora dele
            .padding(horizontal = 17.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        content = conteudo,
    )
}

/** Texto da .linha-sheet. */
@Composable
fun RowScope.TextoLinha(texto: String) {
    Text(texto, color = LocalPaleta.current.texto, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 1.55.em, modifier = Modifier.weight(1f))
}

/**
 * Painel que sobe de baixo (.bottom-sheet e .painel-a11y no celular): raio 24 no topo, alça,
 * cabeçalho com título e fechar, conteúdo rolável. O padrão é o .painel-a11y; o .bottom-sheet
 * (Ajustes) muda as medidas abaixo.
 * @param alturaMaxima fração da altura da tela para o painel inteiro (max-height: 92dvh)
 * @param alcaTopo distância da alça ao topo do painel
 * @param aposCabecalho espaço entre o cabeçalho e o conteúdo
 * @param espacoItens espaço entre os blocos do conteúdo (gap do .painel-a11y, margem do .sheet-grupo)
 * @param espacoFinal espaço embaixo, acima da barra de navegação
 * @param cabecalhoFixo cabeçalho parado enquanto o conteúdo rola (sticky no .painel-a11y; no
 *   .bottom-sheet ele rola junto)
 */
@Composable
fun Folha(
    titulo: String,
    fechar: () -> Unit,
    descricaoFechar: String = "Fechar",
    fundo: Color = LocalPaleta.current.superficie,
    alturaMaxima: Float = 0.92f,
    alcaTopo: Dp = 12.dp,
    aposCabecalho: Dp = 24.dp,
    espacoItens: Dp = 18.dp,
    espacoFinal: Dp = 20.dp,
    cabecalhoFixo: Boolean = true,
    conteudo: @Composable ColumnScope.(fecharAnimado: (() -> Unit) -> Unit) -> Unit,
) {
    val p = LocalPaleta.current
    val estado = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val escopo = rememberCoroutineScope()
    val fecharAnimado: (() -> Unit) -> Unit = { depois -> escopo.launch { estado.hide() }.invokeOnCompletion { fechar(); depois() } }
    // O max-height do HTML vale para o painel inteiro: do limite saem a alça e a área da barra de navegação
    val densidadeAtual = LocalDensity.current
    val altura = with(densidadeAtual) {
        (LocalWindowInfo.current.containerSize.height * alturaMaxima).toDp() - alcaTopo - 4.dp -
            WindowInsets.navigationBars.getBottom(densidadeAtual).toDp()
    }
    // Janela criada com a densidade base; o conteúdo volta a usar a escala do texto
    val escalada = LocalDensity.current
    // Tablet: o painel tem no máximo 640 dp e fica encostado à direita (o ModalBottomSheet só
    // sabe centralizar). A folha ocupa a largura toda, transparente; à esquerda do painel, um
    // toque fecha, como no véu. No HTML: .bottom-sheet / .painel-a11y na faixa de tablet.
    val tablet = LocalJanela.current.faixa.tablet
    val alca = @Composable {
        Box(Modifier.padding(top = alcaTopo).size(44.dp, 4.dp).clip(RoundedCornerShape(50)).background(p.bordaForte))
    }
    CompositionLocalProvider(LocalDensity provides (LocalDensidadeBase.current ?: escalada)) {
    ModalBottomSheet(
        onDismissRequest = fechar,
        sheetState = estado,
        sheetMaxWidth = if (tablet) Dp.Unspecified else BottomSheetDefaults.SheetMaxWidth,
        containerColor = if (tablet) Color.Transparent else fundo,
        contentColor = p.texto,
        scrimColor = Color(0x80140F0A),
        shape = if (tablet) RectangleShape else RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = if (tablet) null else alca,
        contentWindowInsets = if (tablet) { { WindowInsets(0) } } else { { BottomSheetDefaults.windowInsets } },
    ) {
        CompositionLocalProvider(LocalDensity provides escalada) {
        if (tablet) {
            Box(Modifier.fillMaxWidth()) {
                Box(
                    Modifier.matchParentSize()
                        .clickable(remember { MutableInteractionSource() }, indication = null) { fecharAnimado {} },
                )
                Column(
                    Modifier.align(Alignment.TopEnd).widthIn(max = 640.dp).fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 24.dp)).background(fundo).navigationBarsPadding(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    alca()
                    CorpoFolha(titulo, descricaoFechar, altura, alcaTopo, aposCabecalho, espacoItens, espacoFinal, cabecalhoFixo, fecharAnimado, conteudo)
                }
            }
        } else {
            CorpoFolha(titulo, descricaoFechar, altura, alcaTopo, aposCabecalho, espacoItens, espacoFinal, cabecalhoFixo, fecharAnimado, conteudo)
        }
        }
    }
    }
}

@Composable
private fun CorpoFolha(
    titulo: String, descricaoFechar: String, altura: Dp, alcaTopo: Dp, aposCabecalho: Dp, espacoItens: Dp,
    espacoFinal: Dp, cabecalhoFixo: Boolean, fecharAnimado: (() -> Unit) -> Unit,
    conteudo: @Composable ColumnScope.(fecharAnimado: (() -> Unit) -> Unit) -> Unit,
) {
        val p = LocalPaleta.current
        // Centro do fechar a 54 px do topo do painel nos dois painéis do HTML
        val cabecalho = @Composable {
            Row(Modifier.fillMaxWidth().padding(top = 28.dp - alcaTopo, bottom = aposCabecalho), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    titulo, color = p.texto, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                BotaoIcone(Icones.Fechar, descricaoFechar) { fecharAnimado {} }
            }
        }
        Column(Modifier.heightIn(max = altura).padding(horizontal = 20.dp)) {
            if (cabecalhoFixo) cabecalho()
            Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = espacoFinal)) {
                if (!cabecalhoFixo) cabecalho()
                Column(verticalArrangement = Arrangement.spacedBy(espacoItens)) { conteudo(fecharAnimado) }
            }
        }
}

/**
 * Cabeçalho das janelas em tela cheia no celular (.modal-header): superfície com borda embaixo,
 * conteúdo à esquerda e o fechar à direita, abaixo da barra de status.
 */
@Composable
fun CabecalhoJanela(fechar: () -> Unit, descricaoFechar: String = "Fechar", conteudo: @Composable RowScope.() -> Unit) {
    val p = LocalPaleta.current
    Row(
        Modifier.fillMaxWidth().background(p.superficie)
            .drawBehind { drawLine(p.borda, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
            // 11 = padding de 10px + a borda de 1px de baixo, que no HTML soma à altura
            .topoSeguro(10.dp).padding(start = 16.dp, end = 16.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, content = conteudo)
        BotaoJanela(Icones.Fechar, descricaoFechar, onClick = fechar)
    }
}

/**
 * padding-top: max(N, env(safe-area-inset-top)) do HTML: a barra de status já serve de margem
 * de cima, em vez de somar as duas.
 */
@Composable
fun Modifier.topoSeguro(minimo: Dp): Modifier =
    this.windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets(top = minimo)))

/** Título h2 das janelas (18px, negrito). */
@Composable
fun TituloJanela(texto: String) {
    Text(texto, color = LocalPaleta.current.texto, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
}

// ─── Avisos (toast) ────────────────────────────────────────────────────────────

/**
 * Avisos curtos na parte de baixo da tela (mostrarToast do HTML): somem depois de 2,2 s e são
 * lidos pelo leitor de tela (anunciar).
 */
object Avisos {
    internal class Aviso(val texto: String, val id: Long)
    internal val lista = mutableStateListOf<Aviso>()
    private var proximo = 0L

    fun mostrar(texto: String) {
        lista.add(Aviso(texto, proximo++))
        while (lista.size > 3) lista.removeAt(0)
    }
}

/** Só anuncia ao leitor de tela, sem aviso visível (anunciar do HTML). */
fun anunciar(view: View, texto: String) {
    view.announceForAccessibility(texto)
}

/** Camada dos avisos; [margemInferior] deixa-os acima da barra de abas. */
@Composable
fun CamadaAvisos(margemInferior: Dp, modifier: Modifier = Modifier) {
    val p = LocalPaleta.current
    val view = LocalView.current
    Column(
        modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = margemInferior),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Avisos.lista.forEach { aviso ->
            key(aviso.id) {
                val visivel = remember { Animatable(0f) }
                val dur = duracao(250)
                LaunchedEffect(Unit) {
                    anunciar(view, aviso.texto)
                    visivel.animateTo(1f, tween(dur))
                    delay(2200)
                    visivel.animateTo(0f, tween(dur))
                    Avisos.lista.remove(aviso)
                }
                Text(
                    aviso.texto, color = p.fundo, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp)
                        .graphicsLayer { alpha = visivel.value }
                        .padding(top = ((1f - visivel.value) * 10f).dp)
                        .widthIn(max = 480.dp)
                        .shadow(12.dp, RoundedCornerShape(50))
                        .clip(RoundedCornerShape(50)).background(p.texto)
                        .padding(horizontal = 20.dp, vertical = 11.dp),
                )
            }
        }
    }
}

/** Botão flutuante (#btn-topo): 50 px, superfície, ícone na primária, entra e sai deslizando. */
@Composable
fun BotaoFlutuante(visivel: Boolean, desenho: DesenhoIcone, descricao: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = LocalPaleta.current
    val dur = duracao(250)
    AnimatedVisibility(
        visible = visivel,
        enter = slideInVertically(tween(dur, easing = EaseOut)) { it * 2 } + fadeIn(tween(dur, easing = EaseOut)),
        exit = slideOutVertically(tween(dur, easing = EaseOut)) { it * 2 } + fadeOut(tween(dur, easing = EaseOut)),
        modifier = modifier,
    ) {
        Box(
            Modifier.size(50.dp).tocavel(0.94f, descricao = descricao, onClick = onClick)
                .shadow(12.dp, CircleShape).clip(CircleShape).background(p.superficie).border(1.dp, p.borda, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icone(desenho, p.primaria, 22.dp) }
    }
}

/** Espaço vertical. */
@Composable
fun Espaco(altura: Dp) = Spacer(Modifier.size(altura))

/**
 * Intensidade (1 → 0) de um destaque passageiro, como as animações cat-alvo (2,4 s, fixo até 45%)
 * e rel-alvo (1,6 s, fixo até 35%) do HTML. [marca] muda a cada novo destaque; null = nenhum.
 */
@Composable
fun intensidadeDestaque(marca: Any?, totalMs: Int, fixo: Float): Float {
    val valor = remember { Animatable(0f) }
    val semAnimacao = LocalSemAnimacao.current
    LaunchedEffect(marca) {
        if (marca == null) { valor.snapTo(0f); return@LaunchedEffect }
        valor.snapTo(1f)
        delay((totalMs * fixo).toLong())
        if (semAnimacao) valor.snapTo(0f) else valor.animateTo(0f, tween((totalMs * (1 - fixo)).toInt(), easing = EaseOut))
    }
    return valor.value
}
