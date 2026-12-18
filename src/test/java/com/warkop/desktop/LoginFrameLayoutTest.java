package com.warkop.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.net.ConnectException;
import java.util.concurrent.CompletionException;
import org.junit.jupiter.api.Test;

class LoginFrameLayoutTest {

    @Test
    void loginSwitchesToStackedCompositionAtNarrowWidths() {
        assertTrue(LoginFrame.usesStackedLayout(600));
        assertTrue(LoginFrame.usesStackedLayout(759));
        assertFalse(LoginFrame.usesStackedLayout(760));
        assertFalse(LoginFrame.usesStackedLayout(1280));
    }

    @Test
    void initialWindowNeverExceedsAvailableScreenArea() {
        assertEquals(new Dimension(1080, 740), LoginFrame.windowSizeFor(1366, 768));
        assertEquals(new Dimension(900, 650), LoginFrame.windowSizeFor(900, 650));
        assertEquals(new Dimension(480, 360), LoginFrame.windowSizeFor(480, 360));
    }

    @Test
    void connectionFailureMessageExplainsLauncherDependencyWithoutLeakingException() {
        String message = LoginFrame.friendlyLoginError(new CompletionException(
                new ConnectException("host detail should not be shown")));
        assertEquals("API belum terhubung. Jalankan layanan melalui Launcher, lalu coba lagi.", message);
        assertFalse(message.contains("host detail"));
    }
}
