package br.com.csv2dmli.nativo

import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.group
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// GERADO a partir dos ícones SVG de config/templates/html-cards/template.html (os mesmos
// desenhos do app HTML). Para atualizar: node scripts/gerar-icones-app-nativo.mjs

internal class Forma(val d: String, val alfa: Float = 1f, val contorno: Float = 0f, val preenche: Boolean = true)

/** Desenho de um ícone; o vetor de cada largura de traço fica guardado. */
class DesenhoIcone private constructor(
    private val nome: String, private val x: Float, private val y: Float, private val w: Float, private val h: Float,
    private val formas: Array<out Forma>,
) {
    private val vetores = HashMap<Int, ImageVector>()

    /** [traco]: multiplica a largura do contorno (--icone-traco do HTML). */
    fun vetor(traco: Float): ImageVector = vetores.getOrPut((traco * 100).toInt()) {
        ImageVector.Builder(nome, 24.dp, 24.dp, w, h).apply {
            group(translationX = -x, translationY = -y) {
                formas.forEach { f ->
                    addPath(
                        addPathNodes(f.d),
                        fill = if (f.preenche) SolidColor(Color.Black) else null,
                        fillAlpha = f.alfa,
                        stroke = if (f.contorno > 0f) SolidColor(Color.Black) else null,
                        strokeLineWidth = f.contorno * traco,
                        strokeLineCap = StrokeCap.Round,
                        strokeLineJoin = StrokeJoin.Round,
                    )
                }
            }
        }.build()
    }

    internal companion object {
        fun criar(nome: String, x: Float, y: Float, w: Float, h: Float, vararg formas: Forma) = DesenhoIcone(nome, x, y, w, h, formas)
    }
}

/**
 * Ícone na cor e no tamanho dados. O traço segue o HTML: 22 px = 1 e ícones menores engrossam a
 * linha (18 px = 1,2; 15 px = 1,45) para ela continuar com ~1 px na tela.
 */
@Composable
fun Icone(desenho: DesenhoIcone, cor: Color, tamanho: Dp, modifier: Modifier = Modifier, traco: Float = maxOf(1f, 22f / tamanho.value)) {
    val vetor = remember(desenho, traco) { desenho.vetor(traco) }
    Icon(vetor, null, modifier.size(tamanho), tint = cor)
}

object Icones {
    val Busca: DesenhoIcone by lazy {
        DesenhoIcone.criar(
            "Busca", 0f, -960f, 960f, 960f,
            Forma("M381.54-350.77q-95.92 0-162.58-66.65-66.65-66.66-66.65-162.58 0-95.92 66.65-162.58 66.66-66.65 162.58-66.65 95.92 0 162.58 66.65 66.65 66.66 66.65 162.58 0 41.69-14.77 80.69t-38.77 66.69l236.31 236.31q5.61 5.62 6 13.77.38 8.16-6 14.54-6.39 6.38-14.16 6.38-7.76 0-14.15-6.38L528.92-404.31q-30 25.54-69 39.54t-78.38 14Zm0-40q79.61 0 134.42-54.81 54.81-54.8 54.81-134.42 0-79.62-54.81-134.42-54.81-54.81-134.42-54.81-79.62 0-134.42 54.81-54.81 54.8-54.81 134.42 0 79.62 54.81 134.42 54.8 54.81 134.42 54.81Z"),
        )
    }
    val Cards: DesenhoIcone by lazy {
        DesenhoIcone.criar(
            "Cards", 0f, -960f, 960f, 960f,
            Forma("M212.31-172.31q-24.84 0-42.42-17.58-17.58-17.57-17.58-42.42v-495.38q0-24.85 17.58-42.42 17.58-17.58 42.42-17.58h535.38q24.85 0 42.42 17.58Q807.69-752.54 807.69-727.69v495.38q0 24.85-17.57 42.42-17.58 17.58-42.42 17.58H212.31Zm0-40h215.38v-535.38H212.31q-8.46 0-14.23 5.77t-5.77 14.23v495.38q0 8.46 5.77 14.23t14.23 5.77Zm255.38 0h280q8.46 0 14.23-5.77t5.77-14.23v-495.38q0-8.46-5.77-14.23t-14.23-5.77h-280v535.38Z"),
        )
    }
    val Lista: DesenhoIcone by lazy {
        DesenhoIcone.criar(
            "Lista", 0f, -960f, 960f, 960f,
            Forma("M320-267.69q-8.54 0-14.27-5.73T300-287.69q0-8.54 5.73-14.27t14.27-5.73h440q8.54 0 14.27 5.73T780-287.69q0 8.54-5.73 14.27t-14.27 5.73H320Zm0-192.31q-8.54 0-14.27-5.73T300-480q0-8.54 5.73-14.27T320-500h440q8.54 0 14.27 5.73T780-480q0 8.54-5.73 14.27T760-460H320Zm0-192.31q-8.54 0-14.27-5.73T300-672.31q0-8.54 5.73-14.27T320-692.31h440q8.54 0 14.27 5.73t5.73 14.27q0 8.54-5.73 14.27t-14.27 5.73H320ZM200-256.92q-12.85 0-22.15-9.31-9.31-9.31-9.31-22.15 0-12.85 9.31-22.16 9.3-9.3 22.15-9.3t22.15 9.3q9.31 9.31 9.31 22.16 0 12.84-9.31 22.15-9.3 9.31-22.15 9.31Zm0-192.31q-12.85 0-22.15-9.31-9.31-9.31-9.31-22.15 0-12.85 9.31-22.16 9.3-9.3 22.15-9.3t22.15 9.3q9.31 9.31 9.31 22.16 0 12.84-9.31 22.15-9.3 9.31-22.15 9.31Zm0-192.31q-12.85 0-22.15-9.3-9.31-9.31-9.31-22.16 0-12.84 9.31-22.15 9.3-9.31 22.15-9.31t22.15 9.31q9.31 9.31 9.31 22.15 0 12.85-9.31 22.16-9.3 9.3-22.15 9.3Z"),
        )
    }
    val Salvo: DesenhoIcone by lazy {
        DesenhoIcone.criar(
            "Salvo", 0f, 0f, 24f, 24f,
            Forma("M7.5 4h9A1.5 1.5 0 0 1 18 5.5V20l-6-3.6L6 20V5.5A1.5 1.5 0 0 1 7.5 4z", contorno = 1f, preenche = false),
        )
    }
    val SalvoMarcado: DesenhoIcone by lazy {
        DesenhoIcone.criar(
            "SalvoMarcado", 0f, 0f, 24f, 24f,
            Forma("M7.5 4h9A1.5 1.5 0 0 1 18 5.5V20l-6-3.6L6 20V5.5A1.5 1.5 0 0 1 7.5 4z", contorno = 1f),
        )
    }
    val Categorias: DesenhoIcone by lazy {
        DesenhoIcone.criar(
            "Categorias", 0f, 0f, 24f, 24f,
            Forma("M8.5 6H20M12.5 12H20M12.5 18H20", contorno = 1f, preenche = false),
            Forma("M3.9,6a1.1,1.1 0 1,0 2.2,0a1.1,1.1 0 1,0 -2.2,0z"),
            Forma("M7.9,12a1.1,1.1 0 1,0 2.2,0a1.1,1.1 0 1,0 -2.2,0z"),
            Forma("M7.9,18a1.1,1.1 0 1,0 2.2,0a1.1,1.1 0 1,0 -2.2,0z"),
        )
    }
    val Ajustes: DesenhoIcone by lazy {
        DesenhoIcone.criar(
            "Ajustes", 0f, -960f, 960f, 960f,
            Forma("M140-267.69q-8.54 0-14.27-5.73T120-287.69q0-8.54 5.73-14.27t14.27-5.73h140q8.54 0 14.27 5.73T300-287.69q0 8.54-5.73 14.27T280-267.69H140Zm0-384.62q-8.54 0-14.27-5.73T120-672.31q0-8.54 5.73-14.27t14.27-5.73h300q8.54 0 14.27 5.73t5.73 14.27q0 8.54-5.73 14.27t-14.27 5.73H140Zm420 504.62q-8.54 0-14.27-5.73T540-168v-239.38q0-8.54 5.73-14.27t14.27-5.73q8.54 0 14.27 5.73T580-407.38v99.69h240q8.54 0 14.27 5.73T840-287.69q0 8.54-5.73 14.27T820-267.69H580V-168q0 8.54-5.73 14.27T560-148Zm-160-192q-8.54 0-14.27-5.73T380-360v-240q0-8.54 5.73-14.27T400-620q8.54 0 14.27 5.73T420-600v80h400q8.54 0 14.27 5.73T840-500q0 8.54-5.73 14.27T820-480H420v120q0 8.54-5.73 14.27T400-340Zm240-312.31q-8.54 0-14.27-5.73T620-672.31V-792q0-8.54 5.73-14.27T640-812q8.54 0 14.27 5.73T660-792v99.69h160q8.54 0 14.27 5.73t5.73 14.27q0 8.54-5.73 14.27t-14.27 5.73H660v40q0 8.54-5.73 14.27T640-652.31Z"),
        )
    }
    val Som: DesenhoIcone by lazy {
        DesenhoIcone.criar(
            "Som", 0f, 0f, 24f, 24f,
            Forma("M4.5 9.5h3l4.5-3.75v12.5L7.5 14.5h-3a.5.5 0 0 1-.5-.5v-4a.5.5 0 0 1 .5-.5z", contorno = 1f, preenche = false),
            Forma("M15 9.25a3.75 3.75 0 0 1 0 5.5M17.5 6.5a7.5 7.5 0 0 1 0 11", contorno = 1f, preenche = false),
        )
    }
    val Pausa: DesenhoIcone by lazy {
        DesenhoIcone.criar(
            "Pausa", 0f, 0f, 24f, 24f,
            Forma("M8,5.5h1a1,1 0 0 1 1,1v11a1,1 0 0 1 -1,1h-1a1,1 0 0 1 -1,-1v-11a1,1 0 0 1 1,-1z", contorno = 1f, preenche = false),
            Forma("M15,5.5h1a1,1 0 0 1 1,1v11a1,1 0 0 1 -1,1h-1a1,1 0 0 1 -1,-1v-11a1,1 0 0 1 1,-1z", contorno = 1f, preenche = false),
        )
    }
    val Play: DesenhoIcone by lazy {
        DesenhoIcone.criar(
            "Play", 0f, 0f, 24f, 24f,
            Forma("M8.5 5.8v12.4a.6.6 0 0 0 .92.5l9.5-6.2a.6.6 0 0 0 0-1L9.42 5.3a.6.6 0 0 0-.92.5z", contorno = 1f, preenche = false),
        )
    }
    val Fechar: DesenhoIcone by lazy {
        DesenhoIcone.criar(
            "Fechar", 0f, 0f, 24f, 24f,
            Forma("M6 6l12 12M18 6 6 18", contorno = 1f, preenche = false),
        )
    }
    val Info: DesenhoIcone by lazy {
        DesenhoIcone.criar(
            "Info", 0f, 0f, 24f, 24f,
            Forma("M3,12a9,9 0 1,0 18,0a9,9 0 1,0 -18,0z", contorno = 1f, preenche = false),
            Forma("M12 11v5.5", contorno = 1f, preenche = false),
            Forma("M11.1,8a0.9,0.9 0 1,0 1.8,0a0.9,0.9 0 1,0 -1.8,0z"),
        )
    }
    val Chevron: DesenhoIcone by lazy {
        DesenhoIcone.criar(
            "Chevron", 0f, 0f, 24f, 24f,
            Forma("M7 9.5l5 5 5-5", contorno = 1f, preenche = false),
        )
    }
    val Voltar: DesenhoIcone by lazy {
        DesenhoIcone.criar(
            "Voltar", 0f, 0f, 24f, 24f,
            Forma("M14.5 5.5 8 12l6.5 6.5", contorno = 1f, preenche = false),
        )
    }
    val Avancar: DesenhoIcone by lazy {
        DesenhoIcone.criar(
            "Avancar", 0f, 0f, 24f, 24f,
            Forma("M9.5 5.5 16 12l-6.5 6.5", contorno = 1f, preenche = false),
        )
    }
    val SetaCima: DesenhoIcone by lazy {
        DesenhoIcone.criar(
            "SetaCima", 0f, 0f, 24f, 24f,
            Forma("M12 19.5v-15M6 10.5l6-6 6 6", contorno = 1f, preenche = false),
        )
    }
    val Acessibilidade: DesenhoIcone by lazy {
        DesenhoIcone.criar(
            "Acessibilidade", 0f, 0f, 24f, 24f,
            Forma("M10.25,4.5a1.75,1.75 0 1,0 3.5,0a1.75,1.75 0 1,0 -3.5,0z", contorno = 1f, preenche = false),
            Forma("M5 8.5l7 1.5 7-1.5M12 10v4.5M12 14.5l-3 6M12 14.5l3 6", contorno = 1f, preenche = false),
        )
    }
    val Olho: DesenhoIcone by lazy {
        DesenhoIcone.criar(
            "Olho", 0f, 0f, 24f, 24f,
            Forma("M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12z", contorno = 1f, preenche = false),
            Forma("M8.75,12a3.25,3.25 0 1,0 6.5,0a3.25,3.25 0 1,0 -6.5,0z", contorno = 1f, preenche = false),
        )
    }
    val Filtro: DesenhoIcone by lazy {
        DesenhoIcone.criar(
            "Filtro", 0f, 0f, 24f, 24f,
            Forma("M4 5h16l-6.2 7.6V19l-3.6-1.8v-4.6L4 5z", contorno = 1f, preenche = false),
        )
    }
    val FiltroAtivo: DesenhoIcone by lazy {
        DesenhoIcone.criar(
            "FiltroAtivo", 0f, 0f, 24f, 24f,
            Forma("M4 5h16l-6.2 7.6V19l-3.6-1.8v-4.6L4 5z", contorno = 1f),
        )
    }
    val Coluna1: DesenhoIcone by lazy {
        DesenhoIcone.criar(
            "Coluna1", 0f, 0f, 24f, 24f,
            Forma("M7,4h10a2,2 0 0 1 2,2v12a2,2 0 0 1 -2,2h-10a2,2 0 0 1 -2,-2v-12a2,2 0 0 1 2,-2z", contorno = 1f, preenche = false),
        )
    }
    val Coluna2: DesenhoIcone by lazy {
        DesenhoIcone.criar(
            "Coluna2", 0f, 0f, 24f, 24f,
            Forma("M5.5,4h4a1.5,1.5 0 0 1 1.5,1.5v13a1.5,1.5 0 0 1 -1.5,1.5h-4a1.5,1.5 0 0 1 -1.5,-1.5v-13a1.5,1.5 0 0 1 1.5,-1.5z", contorno = 1f, preenche = false),
            Forma("M14.5,4h4a1.5,1.5 0 0 1 1.5,1.5v13a1.5,1.5 0 0 1 -1.5,1.5h-4a1.5,1.5 0 0 1 -1.5,-1.5v-13a1.5,1.5 0 0 1 1.5,-1.5z", contorno = 1f, preenche = false),
        )
    }
    val SemImagem: DesenhoIcone by lazy {
        DesenhoIcone.criar(
            "SemImagem", 0f, 0f, 24f, 24f,
            Forma("M6,5h12a2.5,2.5 0 0 1 2.5,2.5v9a2.5,2.5 0 0 1 -2.5,2.5h-12a2.5,2.5 0 0 1 -2.5,-2.5v-9a2.5,2.5 0 0 1 2.5,-2.5z", contorno = 1f, preenche = false),
            Forma("M7.4,9.75a1.6,1.6 0 1,0 3.2,0a1.6,1.6 0 1,0 -3.2,0z", contorno = 1f, preenche = false),
            Forma("M4 16.5l4.6-4.3a1 1 0 0 1 1.35 0L13 15l2.4-2.2a1 1 0 0 1 1.35 0L20 15.8", contorno = 1f, preenche = false),
        )
    }
}
