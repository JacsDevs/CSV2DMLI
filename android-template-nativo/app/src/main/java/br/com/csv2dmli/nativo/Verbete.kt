@file:OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)

package br.com.csv2dmli.nativo

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

// Card e verbete com a marcação dos modelos do HTML (card.tmpl, entrada.tmpl e lista.tmpl) e
// o CSS de config/templates/html-cards/template.html no celular (.card, .dict-*).

/** Onde o verbete aparece: aberto em tela cheia (entrada.tmpl) ou no modo Lista (lista.tmpl). */
enum class LugarVerbete { ABERTO, LISTA }

/** Filtro das imagens do HTML: saturate(0.88) nos cards e saturate(0.9) nas mídias. */
private fun saturacao(s: Float) = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(s) })

// ─── Mídia ─────────────────────────────────────────────────────────────────────

/**
 * Botão redondo de áudio/vídeo (.btn-audio, 34 px; [pequeno] .btn-audio-sm, 28 px): som, pausa
 * enquanto toca (na cor de acento), ou play para vídeo.
 */
@Composable
fun BotaoMidia(caminho: String, video: Boolean, acoes: AcoesMidia, descricao: String, pequeno: Boolean = false) {
    val p = LocalPaleta.current
    val dono = remember { Any() }
    // Com o vídeo aberto, o próprio botão mostra que está tocando (e fecha ao tocar de novo)
    val videoAberto = video && acoes.video.value?.dono === dono
    val tocando = videoAberto || (!video && acoes.audio.tocando.value == caminho && acoes.leitura.value == null)
    val tamanho = if (pequeno) 28.dp else 34.dp
    Box(
        Modifier.size(tamanho).then(if (video) Modifier.donoDoVideo(acoes, dono) else Modifier)
            .tocavel(0.92f, descricao = when {
                videoAberto -> "Fechar vídeo de "
                video -> "Assistir "
                tocando -> "Parar "
                else -> "Ouvir "
            } + descricao) { if (video) acoes.alternarVideo(caminho, dono) else acoes.tocarAudio(caminho) }
            .clip(CircleShape).background(if (tocando) p.acento else p.primariaClara)
            .border(1.dp, if (tocando) Color.Transparent else p.borda, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icone(
            when { videoAberto -> Icones.Pausa; video -> Icones.Play; tocando -> Icones.Pausa; else -> Icones.Som },
            if (tocando) p.acentoContraste else p.primaria, if (pequeno) 15.dp else 18.dp,
        )
    }
}

/** Imagem dos assets ou de um pacote baixado, recortada ou contida em [modifier]. */
@Composable
fun ImagemMidia(
    caminho: String, midias: MidiasOffline, modifier: Modifier, ladoMaximo: Int,
    escala: ContentScale = ContentScale.Crop, filtro: ColorFilter? = null,
) {
    val p = LocalPaleta.current
    val context = LocalContext.current
    val bitmap by produceState<android.graphics.Bitmap?>(null, caminho) {
        value = midias.uri(caminho, pedirSeFaltar = false)?.let { CarregadorImagens.carregar(context, it, ladoMaximo) }
    }
    Box(modifier.background(p.superficie2)) {
        bitmap?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = escala, colorFilter = filtro) }
    }
}

/** Imagem na proporção dela, na largura toda (img { width: 100% } com altura automática). */
@Composable
private fun ImagemNatural(caminho: String, midias: MidiasOffline, descricao: String) {
    val context = LocalContext.current
    val bitmap by produceState<android.graphics.Bitmap?>(null, caminho) {
        value = midias.uri(caminho, pedirSeFaltar = false)?.let { CarregadorImagens.carregar(context, it, 1200) }
    }
    val b = bitmap
    if (b == null || b.height == 0) {
        Box(Modifier.fillMaxWidth().aspectRatio(4f / 3f))
    } else {
        Image(
            b.asImageBitmap(), descricao.ifBlank { null }, Modifier.fillMaxWidth().aspectRatio(b.width.toFloat() / b.height),
            contentScale = ContentScale.Fit, colorFilter = saturacao(0.9f),
        )
    }
}

/**
 * Vídeo da acepção no próprio quadro (<video controls> do HTML): parado mostra o play; tocando,
 * os controles do player. Um vídeo por vez.
 */
@Composable
private fun VideoEmbutido(caminho: String, acoes: AcoesMidia) {
    val dono = remember { Any() }
    val ativo = acoes.videoEmbutido.value === dono
    DisposableEffect(dono) { onDispose { if (acoes.videoEmbutido.value === dono) acoes.videoEmbutido.value = null } }
    Box(
        Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        if (ativo) {
            val context = LocalContext.current
            val uri = remember(caminho) { acoes.midias.uri(caminho, pedirSeFaltar = false) }
            if (uri != null) {
                val player = remember(uri) {
                    ExoPlayer.Builder(context).build().apply {
                        setMediaItem(MediaItem.fromUri(uri))
                        prepare()
                        playWhenReady = true
                    }
                }
                DisposableEffect(player) {
                    val ouvinte = object : Player.Listener {
                        override fun onPlayerError(error: PlaybackException) {
                            Avisos.mostrar("Não foi possível reproduzir o vídeo.")
                            acoes.videoEmbutido.value = null
                        }
                    }
                    player.addListener(ouvinte)
                    onDispose { player.removeListener(ouvinte); player.release() }
                }
                AndroidView(
                    factory = {
                        PlayerView(it).apply {
                            this.player = player
                            setShowNextButton(false)
                            setShowPreviousButton(false)
                            setBackgroundColor(android.graphics.Color.BLACK)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        } else {
            Box(
                Modifier.fillMaxSize().tocavel(0.99f, descricao = "Assistir vídeo") {
                    // Pede o pacote se a mídia ainda não foi baixada
                    if (acoes.midias.uri(caminho) == null) return@tocavel
                    acoes.pararTudo()
                    acoes.videoEmbutido.value = dono
                },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(56.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.9f)), contentAlignment = Alignment.Center) {
                    Icone(Icones.Play, Color.Black, 28.dp)
                }
            }
        }
    }
}

/** Moldura de uma mídia do verbete (.dict-media-card), sem raio; a largura vem de [GradeMidias]. */
@Composable
private fun MolduraMidia(modifier: Modifier = Modifier, conteudo: @Composable () -> Unit) {
    val p = LocalPaleta.current
    Column(modifier.background(p.superficie).border(1.dp, p.borda)) { conteudo() }
}

/**
 * Mídias do verbete (.dict-media-carousel). No celular, uma por linha com 85% da largura. No
 * tablet, 2 colunas iguais numa faixa de no máximo 800dp (em pé e deitado), alinhadas pelo topo
 * e na proporção natural de cada uma; uma mídia sozinha (ou a última, se ímpar) fica com a
 * largura de uma coluna.
 */
@Composable
private fun <T> GradeMidias(itens: List<T>, item: @Composable (T, Modifier) -> Unit) {
    if (!LocalJanela.current.faixa.tablet) {
        Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            itens.forEach { item(it, Modifier.fillMaxWidth(0.85f)) }
        }
        return
    }
    Column(Modifier.padding(top = 14.dp).widthIn(max = 800.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        itens.chunked(2).forEach { par ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                par.forEach { item(it, Modifier.weight(1f)) }
                if (par.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

// ─── Card (card.tmpl) ──────────────────────────────────────────────────────────

/**
 * Card do termo: [categoria] (só em Salvos), termo e pronúncia, tradução, classe (com
 * Detalhes) e a imagem à direita, entre 3:2 e 1:1 conforme a altura do texto (LinhaComMiniatura);
 * [compacto] (escolha "2" do seletor, body.densidade-2 do HTML): a imagem em cima, em 3:2, e o
 * texto menor; sem foto, a área cinza no lugar dela (AreaSemImagem). [alturaImagem]: no tablet,
 * a altura da imagem do compacto (recortada); null = 3:2 na largura do card.
 */
@Composable
fun Cartao(
    e: Entrada, compacto: Boolean, detalhes: Boolean, mostrarCategoria: Boolean, acoes: AcoesMidia, modifier: Modifier,
    alturaImagem: Dp? = null, abrir: () -> Unit,
) {
    val p = LocalPaleta.current
    val imagem = e.primeiraImagem?.takeIf { acoes.midias.existe(it) }
    val forma = RoundedCornerShape(Raios.normal)
    val nomeAcessivel = if (e.modoPortugues) "${e.destaque}, ${e.termo}" else e.termo + (if (e.traducaoPrincipal.isNotBlank()) ", ${e.traducaoPrincipal}" else "")
    Box(
        modifier.tocavel(0.99f, descricao = "$nomeAcessivel. Abrir detalhes", onClick = abrir)
            .clip(forma).background(p.superficie).border(1.dp, p.borda, forma),
    ) {
        val tamanhoTermo = if (compacto) 16.sp else 18.sp
        val texto: @Composable (Modifier) -> Unit = { mod ->
            Column(mod, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (mostrarCategoria && e.trilhaCategoria.isNotBlank()) {
                    Text(e.trilhaCategoria, color = p.textoSecundario, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                if (e.modoPortugues) {
                    Text(textoFormatado(e.destaque), color = p.primaria, fontSize = tamanhoTermo, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp, lineHeight = 1.3.em)
                    TermoDoCard(e, acoes, p.texto, 14.sp, FontWeight.SemiBold, TextUnit.Unspecified, Modifier.padding(top = 2.dp))
                } else {
                    TermoDoCard(e, acoes, p.primaria, tamanhoTermo, FontWeight.Bold, 1.3.em)
                    if (e.traducaoPrincipal.isNotBlank()) Text(textoFormatado(e.traducaoPrincipal), color = p.textoSecundario, fontSize = 14.sp, lineHeight = 1.55.em)
                }
                // Rodapé = classe gramatical, só com "Detalhes" (a transcrição fica na lista e no verbete)
                if (detalhes && e.classe.isNotBlank()) Etiqueta(e.classe, Modifier.padding(top = 6.dp))
            }
        }
        if (compacto) {
            Column(Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val tamanho = if (alturaImagem != null) Modifier.fillMaxWidth().height(alturaImagem) else Modifier.fillMaxWidth().aspectRatio(3f / 2f)
                if (imagem != null) {
                    ImagemMidia(
                        imagem, acoes.midias, tamanho.clip(RoundedCornerShape(Raios.pequeno)), 400,
                        filtro = saturacao(0.88f),
                    )
                } else {
                    AreaSemImagem(tamanho.clip(RoundedCornerShape(Raios.pequeno)))
                }
                texto(Modifier.fillMaxWidth())
            }
        } else {
            // 1 dp a mais: no HTML a borda de 1 px do .card fica fora do padding
            LinhaComMiniatura(
                Modifier.padding(15.dp),
                texto = { texto(Modifier) },
                miniatura = imagem?.let { { ImagemMidia(it, acoes.midias, Modifier.clip(RoundedCornerShape(Raios.pequeno)), 300, filtro = saturacao(0.88f)) } },
            )
        }
    }
}

/**
 * Card deitado: texto à esquerda e miniatura de 84 dp à direita, os dois centralizados na altura.
 * A miniatura acompanha a altura do texto: 3:2 (56 dp) com texto curto, crescendo até 1:1 (84 dp)
 * quando ele quebra em mais linhas, e para aí. No HTML: .card-media (template.html).
 */
@Composable
private fun LinhaComMiniatura(modifier: Modifier, texto: @Composable () -> Unit, miniatura: (@Composable () -> Unit)?) {
    Layout(content = { texto(); miniatura?.invoke() }, modifier = modifier, measurePolicy = MedidaLinhaComMiniatura)
}

/**
 * Medida de LinhaComMiniatura. A altura intrínseca é declarada aqui porque a fileira de cards usa
 * height(IntrinsicSize.Max): sem isso o Compose somaria a altura natural do bitmap da miniatura
 * (Image com fillMaxSize), e o card ficava com um vão embaixo assim que a foto carregava.
 */
private object MedidaLinhaComMiniatura : MeasurePolicy {
    private const val LARGURA_MINI = 84
    private const val ALTURA_MIN_MINI = 56
    private const val VAO = 14

    override fun MeasureScope.measure(medidas: List<Measurable>, c: Constraints): MeasureResult {
        val larguraMini = LARGURA_MINI.dp.roundToPx()
        val temMini = medidas.size > 1
        val larguraTexto = if (temMini) (c.maxWidth - larguraMini - VAO.dp.roundToPx()).coerceAtLeast(0) else c.maxWidth
        val t = medidas[0].measure(Constraints(minWidth = larguraTexto, maxWidth = larguraTexto))
        val m = if (temMini) {
            medidas[1].measure(Constraints.fixed(larguraMini, t.height.coerceIn(ALTURA_MIN_MINI.dp.roundToPx(), larguraMini)))
        } else null
        val altura = maxOf(t.height, m?.height ?: 0).coerceIn(c.minHeight, c.maxHeight)
        return layout(c.maxWidth, altura) {
            t.place(0, (altura - t.height) / 2)
            m?.place(c.maxWidth - larguraMini, (altura - m.height) / 2)
        }
    }

    private fun IntrinsicMeasureScope.altura(medidas: List<IntrinsicMeasurable>, largura: Int, max: Boolean): Int {
        val larguraMini = LARGURA_MINI.dp.roundToPx()
        val temMini = medidas.size > 1
        val larguraTexto = if (temMini) (largura - larguraMini - VAO.dp.roundToPx()).coerceAtLeast(0) else largura
        val t = if (max) medidas[0].maxIntrinsicHeight(larguraTexto) else medidas[0].minIntrinsicHeight(larguraTexto)
        return if (temMini) maxOf(t, ALTURA_MIN_MINI.dp.roundToPx()) else t
    }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(medidas: List<IntrinsicMeasurable>, width: Int) = altura(medidas, width, false)
    override fun IntrinsicMeasureScope.maxIntrinsicHeight(medidas: List<IntrinsicMeasurable>, width: Int) = altura(medidas, width, true)

    private fun IntrinsicMeasureScope.largura(medidas: List<IntrinsicMeasurable>, height: Int, max: Boolean): Int {
        val t = if (max) medidas[0].maxIntrinsicWidth(height) else medidas[0].minIntrinsicWidth(height)
        return if (medidas.size > 1) t + (LARGURA_MINI + VAO).dp.roundToPx() else t
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(medidas: List<IntrinsicMeasurable>, height: Int) = largura(medidas, height, false)
    override fun IntrinsicMeasureScope.maxIntrinsicWidth(medidas: List<IntrinsicMeasurable>, height: Int) = largura(medidas, height, true)
}

/**
 * Card compacto sem foto: área cinza (7% da cor do texto sobre a superfície, acompanha o tema)
 * com um ícone de imagem quase transparente, no tamanho da foto. Decorativa: sem descrição.
 * No HTML: .card-media-vazia (template.html).
 */
@Composable
private fun AreaSemImagem(modifier: Modifier) {
    val p = LocalPaleta.current
    Box(modifier.background(lerp(p.superficie, p.texto, 0.07f)), contentAlignment = Alignment.Center) {
        Icone(Icones.SemImagem, p.texto.copy(alpha = 0.16f), 40.dp, traco = 1.1f)
    }
}

// ─── Verbete (entrada.tmpl e lista.tmpl) ───────────────────────────────────────

/**
 * Verbete inteiro (.dict-entry): cabeçalho, acepções e relações.
 * @param mostrarCategoria pílula da categoria na fileira (lista.tmpl em A–Z e em Salvos)
 * @param abrirRelacao termo relacionado tocado (id da entrada)
 */
@Composable
fun Verbete(
    e: Entrada, lugar: LugarVerbete, detalhes: Boolean, mostrarCategoria: Boolean, acoes: AcoesMidia,
    navegar: (Tela) -> Unit, abrirRelacao: (String) -> Unit, modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Na lista, o marcador de salvar fica no canto: o cabeçalho não passa por baixo dele
        CabecalhoVerbete(e, lugar, detalhes, mostrarCategoria, acoes, if (lugar == LugarVerbete.LISTA) 52.dp else 0.dp)
        e.acepcoes.forEachIndexed { i, a ->
            Sentido(a, if (e.acepcoes.size > 1) "${i + 1}." else "", acoes, navegar, chave = "${e.chave}#$i", lista = lugar == LugarVerbete.LISTA)
        }
        if (e.relacoes.isNotEmpty()) Relacoes(e.relacoes, abrirRelacao, lista = lugar == LugarVerbete.LISTA)
    }
}

/**
 * Termo seguido do botão de pronúncia, num texto só: o botão vai como conteúdo inline grudado
 * na última palavra.
 * Se o termo quebrar a linha, o botão o acompanha em vez de ficar na lateral, entre as linhas,
 * como acontecia com Row { Text; Botão } (e um termo que ocupava a largura toda sumia com o botão).
 * [respiro]: espaço entre o texto e o botão. Sem [midia] fica só o texto.
 */
@Composable
private fun TextoComMidia(
    texto: AnnotatedString, midia: Pronuncia?, acoes: AcoesMidia, descricao: String,
    color: Color, fontSize: TextUnit, fontWeight: FontWeight, lineHeight: TextUnit, modifier: Modifier = Modifier,
    fontFamily: FontFamily? = null, letterSpacing: TextUnit = TextUnit.Unspecified, pequeno: Boolean = false, respiro: Dp = 8.dp,
) {
    // O WORD JOINER (U+2060) proíbe a quebra entre a palavra e o placeholder: sem ele o Android
    // pode quebrar ali e deixar o botão sozinho na linha de baixo. Ele também serve de texto do
    // placeholder, no lugar do "\uFFFD" padrão, que o leitor de tela anunciaria no título.
    val completo = if (midia == null) texto else buildAnnotatedString {
        append(texto); append('\u2060'); appendInlineContent(ID_BOTAO_MIDIA, alternateText = "\u2060")
    }
    val inline = if (midia == null) emptyMap() else mapOf(ID_BOTAO_MIDIA to botaoInline(midia, acoes, descricao, pequeno, respiro))
    Text(
        completo, color = color, fontSize = fontSize, fontWeight = fontWeight, fontFamily = fontFamily, lineHeight = lineHeight,
        letterSpacing = letterSpacing, inlineContent = inline, modifier = modifier,
    )
}

private const val ID_BOTAO_MIDIA = "botao-midia"

/** Botão de mídia como conteúdo inline do texto, com [respiro] antes dele. */
@Composable
private fun botaoInline(midia: Pronuncia, acoes: AcoesMidia, descricao: String, pequeno: Boolean, respiro: Dp): InlineTextContent {
    // Placeholder em sp convertido da medida em dp: não cresce com a escala de fonte (o botão é em dp)
    val lado = if (pequeno) 28.dp else 34.dp
    val (largura, altura) = with(LocalDensity.current) { (respiro + lado).toSp() to lado.toSp() }
    return InlineTextContent(Placeholder(largura, altura, PlaceholderVerticalAlign.TextCenter)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
            BotaoMidia(midia.arquivo, midia.video, acoes, descricao, pequeno)
        }
    }
}

/**
 * Termo do card (.card-termo-parte): as variantes correm num texto só, cada uma com o seu botão
 * de pronúncia grudado na última palavra dela (a pronúncia i é a da variante i). Texto único e
 * não FlowRow porque a fileira de cards mede a altura pelo intrínseco, que o FlowRow erra quando
 * o texto quebra (o card cortava o termo). A linha pode quebrar entre as palavras e entre o botão
 * de uma variante e o "~" da seguinte; o "~" fica com a variante que ele abre.
 */
@Composable
private fun TermoDoCard(
    e: Entrada, acoes: AcoesMidia, cor: Color, tamanho: TextUnit, peso: FontWeight, alturaLinha: TextUnit,
    modifier: Modifier = Modifier,
) {
    val partes = e.partesTermo
    val midias = partes.indices.map { i -> e.pronuncias.getOrNull(i)?.takeIf { acoes.midias.existe(it.arquivo) } }
    val texto = buildAnnotatedString {
        partes.forEachIndexed { i, parte ->
            if (i > 0) {
                append(' ')
                withStyle(SpanStyle(color = cor.copy(alpha = cor.alpha * 0.5f))) { append("~") }
                append('\u00A0')
            }
            append(parte)
            // WORD JOINER: proíbe a quebra entre a palavra e o botão (ver TextoComMidia)
            if (midias[i] != null) { append('\u2060'); appendInlineContent("$ID_BOTAO_MIDIA-$i", alternateText = "\u2060") }
        }
    }
    val inline = buildMap {
        midias.forEachIndexed { i, m -> if (m != null) put("$ID_BOTAO_MIDIA-$i", botaoInline(m, acoes, "pronúncia de ${partes[i]}", pequeno = true, respiro = 6.dp)) }
    }
    Text(
        texto, color = cor, fontSize = tamanho, fontWeight = peso, fontFamily = FonteVernaculo, lineHeight = alturaLinha,
        inlineContent = inline, modifier = modifier,
    )
}

/**
 * Termo do verbete com as variantes ("yõ ~ yõtam"), cada uma com o seu botão de pronúncia logo
 * depois dela (.dict-termo-parte): a pronúncia i é a da variante i. As variantes quebram entre si;
 * o "~" abre a variante e desce junto com ela. [titulo]: cada variante é um título para o leitor de tela.
 */
@Composable
private fun VariantesComMidia(
    e: Entrada, acoes: AcoesMidia, cor: Color, tamanho: TextUnit, peso: FontWeight, alturaLinha: TextUnit,
    modifier: Modifier = Modifier, titulo: Boolean = false,
) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        e.partesTermo.forEachIndexed { i, parte ->
            val texto = buildAnnotatedString {
                if (i > 0) {
                    withStyle(SpanStyle(color = cor.copy(alpha = cor.alpha * 0.5f))) { append("~") }
                    append('\u00A0')
                }
                append(parte)
            }
            TextoComMidia(
                texto, e.pronuncias.getOrNull(i)?.takeIf { acoes.midias.existe(it.arquivo) }, acoes, "pronúncia de $parte",
                color = cor, fontSize = tamanho, fontWeight = peso, fontFamily = FonteVernaculo, lineHeight = alturaLinha,
                modifier = Modifier.align(Alignment.CenterVertically).then(if (titulo) Modifier.semantics { heading() } else Modifier),
            )
        }
    }
}

/** .dict-header: tradução em destaque (português), termo com as variantes, pílulas e descrição. */
@Composable
private fun CabecalhoVerbete(
    e: Entrada, lugar: LugarVerbete, detalhes: Boolean, mostrarCategoria: Boolean, acoes: AcoesMidia, recuo: androidx.compose.ui.unit.Dp,
) {
    val p = LocalPaleta.current
    // Headword 28 no verbete aberto e 24 na lista (celular); no modo português desce para 21, peso 600
    val (tamanho, peso, cor) = when {
        e.modoPortugues -> Triple(21.sp, FontWeight.SemiBold, p.texto)
        lugar == LugarVerbete.ABERTO -> Triple(28.sp, FontWeight.Bold, p.primaria)
        else -> Triple(24.sp, FontWeight.Bold, p.primaria)
    }
    val partes = e.partesTermo
    // Pronúncias além de uma por parte do termo vão para a fileira de pílulas (AUDIOS_ADICIONAIS)
    val adicionais = e.pronuncias.drop(partes.size).filter { acoes.midias.existe(it.arquivo) }
    val categoria = mostrarCategoria && e.trilhaCategoria.isNotBlank()
    val classe = detalhes && e.classe.isNotBlank()
    val ipas = if (detalhes) listOf(e.fonemica, e.fonetica).filter { it.isNotBlank() } else emptyList()
    Column(Modifier.padding(bottom = 10.dp)) {
        Column(Modifier.padding(end = recuo), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (e.modoPortugues) {
                Text(
                    textoFormatado(e.destaque), color = p.primaria, fontSize = 28.sp, fontWeight = FontWeight.Bold, lineHeight = 1.2.em,
                    modifier = Modifier.semantics { heading() },
                )
            }
            VariantesComMidia(e, acoes, cor, tamanho, peso, 1.25.em, titulo = !e.modoPortugues)
            if (categoria || classe || adicionais.isNotEmpty() || ipas.isNotEmpty()) {
                FlowRow(
                    Modifier.padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val centro = Modifier.align(Alignment.CenterVertically)
                    if (categoria) Etiqueta(e.trilhaCategoria, centro, borda = true)
                    if (classe) Etiqueta(e.classe, centro)
                    adicionais.forEach { Box(centro) { BotaoMidia(it.arquivo, it.video, acoes, "variação", pequeno = true) } }
                    ipas.forEach { Box(centro) { ChipIpa(it) } }
                }
            }
        }
        if (e.descricao.isNotBlank()) {
            Text(
                textoFormatado(e.descricao), color = p.textoSecundario, fontSize = 16.sp, lineHeight = 1.5.em,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

/** Transcrição (.dict-audio-chip com .dict-chip-ipa): pílula de 15 px na fonte da língua. */
@Composable
private fun ChipIpa(ipa: String) {
    val p = LocalPaleta.current
    val forma = RoundedCornerShape(50)
    Text(
        ipa, color = p.textoSecundario, fontSize = 15.sp, fontFamily = FonteVernaculo, lineHeight = 1.2.em,
        modifier = Modifier.clip(forma).background(p.superficie2).border(1.dp, p.borda, forma).padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

/** Acepção (.dict-sense-card): número, tradução e definição, exemplos, mídias, notas e textos. */
@Composable
private fun Sentido(a: Acepcao, numero: String, acoes: AcoesMidia, navegar: (Tela) -> Unit, chave: String, lista: Boolean = false) {
    val p = LocalPaleta.current
    // Modo lista: a linha de antes dos exemplos vira um sublinhado do significado, do tamanho do
    // texto (a FlowRow mede só o conteúdo), e some a linha entre exemplos — competiam com a borda curva.
    val sublinharSignificado = lista && a.exemplos.isNotEmpty()
    Column {
        if (numero.isNotEmpty() || a.traducao.isNotBlank() || a.descricao.isNotBlank()) {
            FlowRow(
                Modifier.then(
                    if (sublinharSignificado) Modifier.drawBehind {
                        val y = size.height - 0.5.dp.toPx()
                        drawLine(p.borda, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                    } else Modifier,
                ).padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (numero.isNotEmpty()) Text(numero, color = p.acentoForte, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                if (a.traducao.isNotBlank()) Text(textoFormatado(a.traducao), color = p.texto, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                if (a.descricao.isNotBlank()) {
                    Text(textoFormatado(a.descricao), color = p.textoSecundario, fontSize = 16.sp, modifier = Modifier.align(Alignment.Bottom))
                }
            }
        }
        if (a.exemplos.isNotEmpty()) {
            Column(
                Modifier.fillMaxWidth().then(
                    if (sublinharSignificado) Modifier
                    else Modifier.drawBehind { drawLine(p.borda, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) },
                ),
            ) {
                a.exemplos.forEachIndexed { i, ex ->
                    Column(
                        Modifier.fillMaxWidth().then(
                            if (!lista && i < a.exemplos.lastIndex) Modifier.drawBehind {
                                drawLine(p.borda, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
                            } else Modifier,
                        ).padding(vertical = 12.dp),
                    ) {
                        val audios = ex.audios.filter { acoes.midias.existe(it) }
                        FlowRow(
                            Modifier.padding(bottom = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (ex.texto.isNotBlank()) {
                                Text(
                                    textoFormatado(ex.texto), color = p.primaria, fontSize = 16.sp, fontFamily = FonteVernaculo,
                                    modifier = Modifier.align(Alignment.CenterVertically),
                                )
                            }
                            audios.forEach { Box(Modifier.align(Alignment.CenterVertically)) { BotaoMidia(it, false, acoes, "exemplo", pequeno = true) } }
                        }
                        if (ex.traducao.isNotBlank()) Text(textoFormatado(ex.traducao), color = p.textoSecundario, fontSize = 16.sp)
                    }
                }
            }
        }
        val imagens = a.imagens.filter { acoes.midias.existe(it.arquivo) }
        if (imagens.isNotEmpty()) {
            GradeMidias(imagens) { img, largura ->
                MolduraMidia(largura.tocavel(0.99f, descricao = img.legenda.ifBlank { "Ampliar imagem" }) { navegar(Tela.Foto(img.arquivo, img.legenda)) }) {
                    Box(Modifier.padding(10.dp)) { ImagemNatural(img.arquivo, acoes.midias, img.legenda) }
                    if (img.legenda.isNotBlank()) {
                        Text(
                            textoFormatado(img.legenda), color = p.textoSecundario, fontSize = 14.sp, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 12.dp),
                        )
                    }
                }
            }
        }
        val videos = a.videos.filter { acoes.midias.existe(it) }
        if (videos.isNotEmpty()) {
            GradeMidias(videos) { v, largura -> MolduraMidia(largura) { Box(Modifier.padding(10.dp)) { VideoEmbutido(v, acoes) } } }
        }
        // Notas (.dict-extra)
        if (a.extras.isNotEmpty()) {
            Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                a.extras.forEach {
                    Text(
                        textoFormatado(it), color = p.acentoForte, fontSize = 14.sp,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(Raios.pequeno)).background(p.acentoClaro)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    )
                }
            }
        }
        a.textos.forEachIndexed { i, t -> CartaoTexto(t, acoes, "$chave/t$i") }
    }
}

/**
 * Texto estruturado (.dict-text-card): título com o botão que lê o texto inteiro, tradução não
 * literal e as frases; a frase tocada (ou lida) fica destacada.
 */
@Composable
private fun CartaoTexto(t: Texto, acoes: AcoesMidia, chave: String) {
    val p = LocalPaleta.current
    val lendo = acoes.leitura.value == chave
    Column(
        Modifier.padding(top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(Raios.normal)).background(p.superficie)
            .border(1.dp, p.borda, RoundedCornerShape(Raios.normal)).padding(14.dp),
    ) {
        Row(Modifier.padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(textoFormatado(t.titulo.ifBlank { "Texto" }), color = p.texto, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f, fill = false))
            // Só as frases com áudio entram na leitura em sequência
            val comAudio = t.frases.mapIndexedNotNull { i, f -> if (f.audio.isNotBlank() && acoes.midias.existe(f.audio)) ("$chave/f$i" as Any) to f.audio else null }
            Box(
                Modifier.size(28.dp).tocavel(0.92f, descricao = if (lendo) "Parar texto" else "Tocar texto") { acoes.lerTexto(chave, comAudio) }
                    .clip(CircleShape).background(if (lendo) p.acento else p.primariaClara)
                    .border(1.dp, if (lendo) Color.Transparent else p.borda, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icone(if (lendo) Icones.Pausa else Icones.Som, if (lendo) p.acentoContraste else p.primaria, 15.dp) }
        }
        if (t.naoLiteral.isNotBlank()) {
            Text(
                textoFormatado(t.naoLiteral), color = p.textoSecundario, fontSize = 16.sp, fontStyle = FontStyle.Italic,
                modifier = Modifier.padding(bottom = 14.dp),
            )
        }
        t.frases.forEachIndexed { i, f -> LinhaFrase(f, "$chave/f$i", acoes) }
    }
}

/** Frase (.dict-text-phrase); ativa: tinta clara, borda e faixa de 4 px na cor primária. */
@Composable
private fun LinhaFrase(f: Frase, chave: String, acoes: AcoesMidia) {
    val p = LocalPaleta.current
    val ativa = acoes.fraseAtiva.value == chave
    val forma = RoundedCornerShape(Raios.pequeno)
    val trazer = remember { BringIntoViewRequester() }
    // Na leitura do texto inteiro, a frase que toca entra na tela (scrollIntoView 'nearest')
    LaunchedEffect(ativa) { if (ativa && acoes.leitura.value != null) trazer.bringIntoView() }
    val temAudio = f.audio.isNotBlank() && acoes.midias.existe(f.audio)
    Column(
        Modifier.padding(bottom = 8.dp).fillMaxWidth().bringIntoViewRequester(trazer)
            .tocavel(0.99f, descricao = if (temAudio) "Ouvir frase: ${f.original}" else null) { acoes.tocarFrase(chave, f.audio) }
            .clip(forma)
            .background(if (ativa) p.primariaClara else p.superficie2)
            .border(1.dp, if (ativa) p.primaria else Color.Transparent, forma)
            .drawBehind { if (ativa) drawRect(p.primaria, size = size.copy(width = 4.dp.toPx())) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                textoFormatado(f.original), color = p.primaria, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                fontFamily = FonteVernaculo, modifier = Modifier.weight(1f, fill = false),
            )
            if (temAudio) {
                val tocando = acoes.audio.tocando.value == f.audio && ativa
                Box(
                    Modifier.size(28.dp).clip(CircleShape).background(if (tocando) p.acento else p.primariaClara)
                        .border(1.dp, if (tocando) Color.Transparent else p.borda, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icone(if (tocando) Icones.Pausa else Icones.Som, if (tocando) p.acentoContraste else p.primaria, 15.dp) }
            }
        }
        if (f.traducao.isNotBlank()) Text(textoFormatado(f.traducao), color = p.textoSecundario, fontSize = 14.sp)
    }
}

/**
 * Relações (.dict-relacoes): "Rótulo: termo, termo" por tipo; o termo com entrada de destino
 * leva ao verbete dele.
 */
@Composable
private fun Relacoes(grupos: List<GrupoRelacao>, abrir: (String) -> Unit, lista: Boolean = false) {
    val p = LocalPaleta.current
    Column(
        Modifier.padding(top = 14.dp).fillMaxWidth()
            // Modo lista: sem a linha de cima (competia com a borda curva); o espaço fica
            .then(if (lista) Modifier else Modifier.drawBehind { drawLine(p.borda, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) })
            .padding(top = 14.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        val estiloLink = TextLinkStyles(SpanStyle(color = p.primaria, fontWeight = FontWeight.Medium, fontFamily = FonteVernaculo))
        grupos.forEach { g ->
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(g.rotulo + ":") }
                    append(" ")
                    g.itens.forEachIndexed { i, item ->
                        if (item.id.isNotBlank()) {
                            withLink(LinkAnnotation.Clickable("rel:${item.id}:$i", estiloLink) { abrir(item.id) }) { append(item.termo) }
                        } else {
                            withStyle(SpanStyle(color = p.primaria, fontWeight = FontWeight.Medium, fontFamily = FonteVernaculo)) { append(item.termo) }
                        }
                        if (i < g.itens.lastIndex) append(", ")
                    }
                },
                color = p.textoSecundario, fontSize = 14.sp,
            )
        }
    }
}
