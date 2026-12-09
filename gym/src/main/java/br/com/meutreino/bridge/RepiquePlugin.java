package br.com.meutreino.bridge;

import android.content.Intent;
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

    @PluginMethod
    public void openClassic(PluginCall call) {
        Intent intent = new Intent().setClassName(getContext(), "br.com.meutreino.MainActivity");
        getActivity().startActivity(intent);
        call.resolve();
    }
}
