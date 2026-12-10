package br.com.csv2dmli.dicionario;

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.webkit.ValueCallback;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

public class MainActivity extends Activity {

    private WebView webView;
    // Só existe quando o app tem pacotes de mídia baixados depois da instalação (ver PonteMidias)
    private PonteMidias ponteMidias;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        webView = findViewById(R.id.webview);
        WebSettings settings = webView.getSettings();

        settings.setJavaScriptEnabled(true);
        // Também dá acesso às mídias dos pacotes baixados (file:// no armazenamento interno)
        settings.setAllowFileAccess(true);
        settings.setDomStorageEnabled(true);
        // Permite áudio sem gesto explícito do utilizador (pronúncia ao clicar)
        settings.setMediaPlaybackRequiresUserGesture(false);

        ponteMidias = PonteMidias.criarSeHouverPacotes(this, webView);
        if (ponteMidias != null) webView.addJavascriptInterface(ponteMidias, "PonteMidias");
        // Cor dos ícones da barra de status/navegação conforme a página (ver PonteSistema)
        webView.addJavascriptInterface(new PonteSistema(this), "PonteSistema");

        webView.setWebViewClient(new WebViewClient());
        webView.loadUrl("file:///android_asset/index.html");

        // Android 16 com targetSdk 36: o "voltar preditivo" vem ligado e o sistema não chama mais
        // onBackPressed(); o voltar chega por este callback. No Android 13 a 15 (sem
        // android:enableOnBackInvokedCallback no manifesto) o sistema ignora o callback e segue
        // chamando onBackPressed(). Os dois caminhos fazem o mesmo: tratarVoltar().
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    new OnBackInvokedCallback() {
                        @Override
                        public void onBackInvoked() {
                            tratarVoltar();
                        }
                    });
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (ponteMidias != null) {
            ponteMidias.registrar();
            // Downloads podem ter avançado com o app em segundo plano
            ponteMidias.atualizar();
        }
    }

    @Override
    protected void onPause() {
        if (ponteMidias != null) ponteMidias.desregistrar();
        super.onPause();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        tratarVoltar();
    }

    @SuppressWarnings("deprecation")
    private void tratarVoltar() {
        if (webView == null) {
            sair();
            return;
        }
        // Primeiro a página: se houver janela aberta (verbete, imagem, painel...), o voltar só a
        // fecha. Não dá para confiar só no histórico: o WebView pula entradas criadas sem toque
        // do usuário. Páginas geradas antes desta função não a têm e caem no comportamento antigo.
        webView.evaluateJavascript(
                "(function(){try{return !!(window.csv2dmliVoltar && window.csv2dmliVoltar());}catch(e){return false;}})()",
                new ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String fechouJanela) {
                        if ("true".equals(fechouJanela)) return;
                        if (webView.canGoBack()) {
                            webView.goBack();
                        } else {
                            sair();
                        }
                    }
                });
    }

    /** O voltar padrão do sistema (sai do app). No Android 13+ Activity.onBackPressed() já não
     *  passa pelo nosso callback, então serve também quando o voltar veio por ele. */
    @SuppressWarnings("deprecation")
    private void sair() {
        MainActivity.super.onBackPressed();
    }
}
