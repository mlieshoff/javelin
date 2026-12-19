package javelin;

import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

record WorkspaceSettings(boolean dark, boolean sessionsVisible, boolean inspectorVisible) {
    static final WorkspaceSettings DEFAULTS = new WorkspaceSettings(false, true, true);

    static WorkspaceSettings load(Preferences preferences) {
        return new WorkspaceSettings(
                preferences.getBoolean("dark", DEFAULTS.dark),
                preferences.getBoolean("sessionsVisible", DEFAULTS.sessionsVisible),
                preferences.getBoolean("inspectorVisible", DEFAULTS.inspectorVisible));
    }

    void save(Preferences preferences) throws BackingStoreException {
        preferences.putBoolean("dark", dark);
        preferences.putBoolean("sessionsVisible", sessionsVisible);
        preferences.putBoolean("inspectorVisible", inspectorVisible);
        preferences.flush();
    }
}
