package br.com.meutreino.bridge;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;
import org.json.JSONObject;

@CapacitorPlugin(
    name = "Repique",
    permissions = {
        @Permission(strings = { Manifest.permission.POST_NOTIFICATIONS }, alias = RepiquePlugin.AVISOS)
    })
public class RepiquePlugin extends Plugin {
    static final String AVISOS = "avisos";

    public interface Source {
        JSONObject trainingSnapshot() throws Exception;
    }

    /**
     * Pede a permissão de notificação, para que o aviso de versão nova (Updates.kt) possa aparecer.
     * Quem avisa é um trabalho em segundo plano, sem tela: a permissão tem de ser pedida aqui.
     * Responde com `granted`: se o app pode notificar depois da resposta do usuário.
     */
    @PluginMethod
    public void ensureNotifications(PluginCall call) {
        if (Build.VERSION.SDK_INT < 33 || getPermissionState(AVISOS) == PermissionState.GRANTED) {
            call.resolve(new JSObject().put("granted", true));
            return;
        }
        requestPermissionForAlias(AVISOS, call, "respostaDosAvisos");
    }

    @PermissionCallback
    private void respostaDosAvisos(PluginCall call) {
        call.resolve(new JSObject().put("granted", getPermissionState(AVISOS) == PermissionState.GRANTED));
    }

    @PluginMethod
    public void readTraining(PluginCall call) {
        try {
            Source source = (Source) getContext().getApplicationContext();
            call.resolve(JSObject.fromJSONObject(source.trainingSnapshot()));
        } catch (Exception e) {
            call.reject("Não foi possível ler o histórico do Repique.", e);
        }
    }

    /** Qual versão do Repique está instalada. A interface compara com a publicada no GitHub. */
    @PluginMethod
    public void appInfo(PluginCall call) {
        try {
            PackageInfo info = getContext().getPackageManager().getPackageInfo(getContext().getPackageName(), 0);
            JSObject out = new JSObject();
            out.put("versionCode", (int) info.getLongVersionCode());
            out.put("versionName", info.versionName);
            call.resolve(out);
        } catch (Exception e) {
            call.reject("Não foi possível ler a versão instalada.", e);
        }
    }

    /**
     * Abre outro aplicativo do aparelho — o Wellhub ou o TotalPass, para o check-in deles.
     * `packages` são os nomes de pacote a tentar, em ordem; o primeiro instalado ganha. Sem nenhum
     * instalado, abre a página dele na Play Store e, se nem ela existir, o site em `web`.
     * Responde com `opened`: "app", "store" ou "web".
     */
    @PluginMethod
    public void openApp(PluginCall call) {
        JSArray names = call.getArray("packages");
        try {
            for (Object name : names == null ? new java.util.ArrayList<>() : names.toList()) {
                Intent go = getContext().getPackageManager().getLaunchIntentForPackage(String.valueOf(name));
                if (go != null) {
                    go.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    getContext().startActivity(go);
                    call.resolve(new JSObject().put("opened", "app"));
                    return;
                }
            }
            String first = names != null && names.length() > 0 ? names.getString(0) : null;
            if (first != null && open(Uri.parse("market://details?id=" + first))) {
                call.resolve(new JSObject().put("opened", "store"));
                return;
            }
            String web = call.getString("web");
            if (web != null && open(Uri.parse(web))) {
                call.resolve(new JSObject().put("opened", "web"));
                return;
            }
            call.reject("Não foi possível abrir o aplicativo.");
        } catch (Exception e) {
            call.reject("Não foi possível abrir o aplicativo.", e);
        }
    }

    /** Quais dos pacotes perguntados estão neste aparelho. Só enxerga os declarados em <queries>. */
    @PluginMethod
    public void installedApps(PluginCall call) {
        JSArray names = call.getArray("packages");
        JSArray found = new JSArray();
        try {
            for (Object name : names == null ? new java.util.ArrayList<>() : names.toList()) {
                if (getContext().getPackageManager().getLaunchIntentForPackage(String.valueOf(name)) != null) {
                    found.put(String.valueOf(name));
                }
            }
        } catch (Exception e) { /* um aparelho que não deixa perguntar responde lista vazia */ }
        call.resolve(new JSObject().put("packages", found));
    }

    private boolean open(Uri uri) {
        Intent go = new Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (go.resolveActivity(getContext().getPackageManager()) == null) return false;
        getContext().startActivity(go);
        return true;
    }
}
