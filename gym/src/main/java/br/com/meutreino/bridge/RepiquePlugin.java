package br.com.meutreino.bridge;

import android.content.pm.PackageInfo;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import org.json.JSONObject;

@CapacitorPlugin(name = "Repique")
public class RepiquePlugin extends Plugin {
    public interface Source {
        JSONObject trainingSnapshot() throws Exception;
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
}
