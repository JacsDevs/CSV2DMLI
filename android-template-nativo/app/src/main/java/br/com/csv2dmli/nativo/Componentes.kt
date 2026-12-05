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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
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
import androidx.compose.ui.unit.sp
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

/** Retorno ao toque dos controles do HTML (transform: scale(...) em :active). */
@Composable
fun Modifier.aoPressionar(interacao: MutableInteractionSource, escala: Float): Modifier {
    val pressionado by interacao.collectIsPressedAsState()
    val valor by animateFloatAsState(if (pressionado) escala else 1f, tween(duracao(160), easing = EaseOut), label = "toque")
    return scale(valor)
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
        modifier.alpha(if (habilitado) 1f else 0.5f).heightIn(min = 44.dp).clip(forma).background(fundo).border(1.dp, borda, forma)
            .tocavel(if (estilo == EstiloBotao.PRIMARIO) 0.98f else 0.97f, habilitado = habilitado, descricao = descricao, onClick = onClick)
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
        Modifier.size(44.dp).clip(CircleShape).tocavel(0.94f, descricao = descricao, onClick = onClick),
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
        modifier.size(44.dp).alpha(if (habilitado) 1f else 0.35f).clip(CircleShape)
            .background(if (ativo) p.acento else p.superficie2)
            .border(1.dp, if (ativo) Color.Transparent else p.borda, CircleShape)
            .tocavel(0.94f, habilitado = habilitado, descricao = descricao, onClick = onClick),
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
        texto, color = p.primaria, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.2.sp, lineHeight = 16.sp,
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
        texto, color = LocalPaleta.current.textoSecundario, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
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
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        content = conteudo,
    )
}

/** Texto da .linha-sheet. */
@Composable
fun RowScope.TextoLinha(texto: String) {
    Text(texto, color = LocalPaleta.current.texto, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
}

/**
 * Painel que sobe de baixo (.bottom-sheet e .painel-a11y no celular): raio 24 no topo, alça,
 * cabeçalho com título e fechar, conteúdo rolável até [alturaMaxima] da tela.
 */
@Composable
fun Folha(
    titulo: String,
    fechar: () -> Unit,
    descricaoFechar: String = "Fechar",
    fundo: Color = LocalPaleta.current.superficie,
    alturaMaxima: Float = 0.92f,
    estado: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    conteudo: @Composable ColumnScope.(fecharAnimado: (() -> Unit) -> Unit) -> Unit,
) {
    val p = LocalPaleta.current
    val escopo = rememberCoroutineScope()
    val fecharAnimado: (() -> Unit) -> Unit = { depois -> escopo.launch { estado.hide() }.invokeOnCompletion { fechar(); depois() } }
    val altura = (LocalConfiguration.current.screenHeightDp * alturaMaxima).dp
    ModalBottomSheet(
        onDismissRequest = fechar,
        sheetState = estado,
        containerColor = fundo,
        contentColor = p.texto,
        scrimColor = Color(0x80140F0A),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = {
            Box(Modifier.padding(top = 8.dp, bottom = 4.dp).size(44.dp, 4.dp).clip(RoundedCornerShape(50)).background(p.bordaForte))
        },
    ) {
        Column(Modifier.heightIn(max = altura).padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    titulo, color = p.texto, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                BotaoIcone(Icones.Fechar, descricaoFechar) { fecharAnimado {} }
            }
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) { conteudo(fecharAnimado) }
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
            .statusBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, content = conteudo)
        BotaoJanela(Icones.Fechar, descricaoFechar, onClick = fechar)
    }
}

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
                        .alpha(visivel.value)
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
            Modifier.size(50.dp).shadow(12.dp, CircleShape).clip(CircleShape).background(p.superficie).border(1.dp, p.borda, CircleShape)
                .tocavel(0.94f, descricao = descricao, onClick = onClick),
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
