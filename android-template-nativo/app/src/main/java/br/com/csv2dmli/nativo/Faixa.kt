package br.com.csv2dmli.nativo

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Faixas de largura da janela, as mesmas do template HTML (bloco "MOBILE" de template.html):
 * celular < 600dp, tablet médio 600–839dp (tablet em pé) e tablet largo ≥ 840dp (deitado).
 * Abaixo de 600dp nada muda: é o app de celular de sempre.
 */
enum class Faixa {
    CELULAR, MEDIA, LARGA;

    val tablet: Boolean get() = this != CELULAR

    companion object {
        fun de(larguraDp: Int): Faixa = when {
            larguraDp >= 840 -> LARGA
            larguraDp >= 600 -> MEDIA
            else -> CELULAR
        }
    }
}

/** Tamanho da janela do app (dp, sem as barras do sistema) e a faixa correspondente. */
data class Janela(val larguraDp: Int, val alturaDp: Int) {
    val faixa: Faixa = Faixa.de(larguraDp)
}

/** Fornecida em App() a partir de LocalConfiguration; acompanha a rotação e o multijanela. */
val LocalJanela = staticCompositionLocalOf { Janela(360, 640) }

/** Margem lateral da lista (contentPadding de Conteudo, padding de .conteudo-principal). */
val MARGEM_LISTA: Dp = 14.dp

/** Vão entre cards (.grid-container { gap: 12px }). */
val VAO_CARDS: Dp = 12.dp

/**
 * Quantas colunas de cards cabem. No celular é a escolha do usuário (1 ou 2). No tablet as
 * colunas saem da largura, como `repeat(auto-fill, minmax(N, 1fr))` do HTML: cards largos
 * (escolha 1) com no mínimo 300dp e compactos (escolha 2) com no mínimo 220dp.
 */
fun colunasDosCards(janela: Janela, escolha: Int): Int {
    if (!janela.faixa.tablet) return escolha
    val minimo = if (escolha == 2) 220 else 300
    val vao = VAO_CARDS.value
    val largura = janela.larguraDp - 2 * MARGEM_LISTA.value
    return maxOf(1, ((largura + vao) / (minimo + vao)).toInt())
}

/** Largura de cada card com [colunas] colunas na janela (para limitar a imagem do card). */
fun larguraDoCard(janela: Janela, colunas: Int): Dp {
    val largura = janela.larguraDp.dp - MARGEM_LISTA * 2
    return (largura - VAO_CARDS * (colunas - 1)) / colunas
}

/**
 * Textos do seletor de cards, iguais a rotulosDensidade() do HTML: no celular a escolha é o
 * número de colunas; no tablet, o tamanho do card.
 */
class RotulosCards(val grupo: String, val linha: String, val opcao1: String, val opcao2: String, val valor1: String, val valor2: String)

fun rotulosCards(tablet: Boolean): RotulosCards =
    if (tablet) RotulosCards("Tamanho dos cards", "Tamanho dos cards", "Cards largos", "Cards compactos", "Largos", "Compactos")
    else RotulosCards("Colunas dos cards", "Colunas nos cards", "1 coluna", "2 colunas", "1", "2")
