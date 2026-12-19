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
        assertEquals(new WorkspaceSettings(false, true, true), WorkspaceSettings.load(node));
    }

    @Test
    void invalidSettingFallsBackWithoutResettingOtherChoices() throws BackingStoreException {
        new WorkspaceSettings(true, false, false).save(node);
        node.put("sessionsVisible", "invalid");
        assertEquals(new WorkspaceSettings(true, true, false), WorkspaceSettings.load(node));
    }

    @Test
    void independentChoicesSurviveReload() throws BackingStoreException {
        var settings = new WorkspaceSettings(true, false, true);
        settings.save(node);
        assertEquals(settings, WorkspaceSettings.load(node));
    }
}
