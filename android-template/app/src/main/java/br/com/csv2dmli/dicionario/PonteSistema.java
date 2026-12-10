package br.com.csv2dmli.dicionario;

import android.app.Activity;
import android.graphics.Color;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowInsetsController;
import android.webkit.JavascriptInterface;

/**
 * Ponte JS → app (window.PonteSistema): cor dos ícones das barras do sistema.
 *
 * Com a página em tela cheia (targetSdk 35+), o que aparece atrás da barra de status e da
 * barra de navegação é a própria página, que muda com o tema e com a janela aberta (barra
 * superior verde, fundo bege, imagem ampliada escura...). O tema do app só conhece o modo
 * claro/escuro do sistema; quem sabe a cor real é o template.html, que chama
 * definirIconesBarras() só quando essa cor muda.
 */
public class PonteSistema {

    private final Activity activity;

    public PonteSistema(Activity activity) {
        this.activity = activity;
    }

    /**
     * @param statusEscuros     true = ícones escuros na barra de status (fundo claro atrás)
     * @param navegacaoEscuros  true = ícones escuros na barra de navegação (fundo claro atrás)
     */
    @JavascriptInterface
    public void definirIconesBarras(final boolean statusEscuros, final boolean navegacaoEscuros) {
        // Chamado na thread da ponte JS; a janela só pode ser mexida na thread da interface
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                aplicar(statusEscuros, navegacaoEscuros);
            }
        });
    }

    /**
     * Cor e ícones das barras. Até o Android 14 a página fica entre as barras, não atrás delas:
     * sem isto a barra de status ficava com a cor fixa do tema (branca), e não verde como o topo
     * da página. Do Android 15 em diante (targetSdk 35+) a página já aparece atrás das barras e
     * o sistema ignora a cor; só os ícones contam.
     *
     * @param corStatus     cor atrás da barra de status, "#rrggbb"
     * @param corNavegacao  cor atrás da barra de navegação, "#rrggbb"
     */
    @JavascriptInterface
    public void definirBarras(final String corStatus, final String corNavegacao,
                              final boolean statusEscuros, final boolean navegacaoEscuros) {
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                pintar(corStatus, corNavegacao, statusEscuros, navegacaoEscuros);
                aplicar(statusEscuros, navegacaoEscuros);
            }
        });
    }

    @SuppressWarnings("deprecation")
    private void pintar(String corStatus, String corNavegacao, boolean statusEscuros, boolean navegacaoEscuros) {
        if (activity.isFinishing() || Build.VERSION.SDK_INT >= 35) return;
        Window janela = activity.getWindow();
        // Fundo claro só onde dá para ter ícones escuros (status: 6+; navegação: 8+); senão
        // ícones brancos ficariam invisíveis e vale mais manter a cor do tema
        if (Build.VERSION.SDK_INT >= 23 || !statusEscuros) {
            Integer cor = cor(corStatus);
            if (cor != null) janela.setStatusBarColor(cor);
        }
        if (Build.VERSION.SDK_INT >= 26 || !navegacaoEscuros) {
            Integer cor = cor(corNavegacao);
            if (cor != null) janela.setNavigationBarColor(cor);
        }
    }

    private static Integer cor(String texto) {
        try {
            return Color.parseColor(texto);
        } catch (RuntimeException e) {
            return null; // nula ou fora do formato: mantém a cor atual
        }
    }

    @SuppressWarnings("deprecation")
    private void aplicar(boolean statusEscuros, boolean navegacaoEscuros) {
        if (activity.isFinishing()) return;
        Window janela = activity.getWindow();

        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controle = janela.getInsetsController();
            if (controle == null) return;
            int status = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS;
            int navegacao = WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            controle.setSystemBarsAppearance(
                    (statusEscuros ? status : 0) | (navegacaoEscuros ? navegacao : 0),
                    status | navegacao);
        } else if (Build.VERSION.SDK_INT >= 23) {
            // Android 6–10: flags antigas. Ícones escuros na navegação só a partir do 8 (API 26)
            View decor = janela.getDecorView();
            int flags = decor.getSystemUiVisibility();
            flags = statusEscuros
                    ? (flags | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR)
                    : (flags & ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
            if (Build.VERSION.SDK_INT >= 26) {
                flags = navegacaoEscuros
                        ? (flags | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR)
                        : (flags & ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
            }
            decor.setSystemUiVisibility(flags);
        }
        // Android 5 (API 21–22): não há ícones escuros nas barras do sistema
    }
}
