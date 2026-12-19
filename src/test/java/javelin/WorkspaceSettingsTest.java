package javelin;

import java.util.UUID;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WorkspaceSettingsTest {
    private final Preferences node = Preferences.userRoot().node("javelin-test-" + UUID.randomUUID());

    @AfterEach
    void removeTestPreferences() throws BackingStoreException {
        node.removeNode();
    }

    @Test
    void missingSettingsOpenBothPanelsInLightMode() {
        WorkspaceSettings loaded = WorkspaceSettings.load(node);

        assertEquals(new WorkspaceSettings(false, true, true), loaded);
    }

    @Test
    void invalidSettingFallsBackWithoutResettingOtherChoices() throws BackingStoreException {
        new WorkspaceSettings(true, false, false).save(node);
        node.put("sessionsVisible", "invalid");
        WorkspaceSettings loaded = WorkspaceSettings.load(node);

        assertEquals(new WorkspaceSettings(true, true, false), loaded);
    }

    @Test
    void independentChoicesSurviveReload() throws BackingStoreException {
        var settings = new WorkspaceSettings(true, false, true);
        settings.save(node);
        WorkspaceSettings loaded = WorkspaceSettings.load(node);

        assertEquals(settings, loaded);
    }
}
