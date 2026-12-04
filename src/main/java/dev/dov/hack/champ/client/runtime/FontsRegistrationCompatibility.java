package dev.dov.hack.champ.client.runtime;

import org.mozilla.javascript.Context;
import org.mozilla.javascript.ScriptRuntime;

public final class FontsRegistrationCompatibility {
    private FontsRegistrationCompatibility() {
    }

    
    public static void reportFailure() {
        try {
            throw Context.reportRuntimeError(
                    ScriptRuntime.getMessageById("msg.bad.parms", "long", "addSchema"));
        } catch (Exception failure) {
            failure.printStackTrace();
        }
    }
}
