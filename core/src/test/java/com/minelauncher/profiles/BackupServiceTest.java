package com.minelauncher.profiles;

import com.minelauncher.utils.FileUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** Backup de um mundo: usado pelo PC e pelo app Android (por isso mora no core). */
class BackupServiceTest {

    @TempDir
    Path tmp;

    private File mundo(File gameDir, String nome) throws IOException {
        File dir = new File(gameDir, "saves/" + nome);
        assertTrue(dir.mkdirs());
        FileUtils.writeString(new File(dir, "level.dat").toPath(), "dados");
        return dir;
    }

    @Test
    void copiaOMundoParaABaseDeBackups() throws IOException {
        File gameDir = tmp.resolve("perfil").toFile();
        File backups = new File(gameDir, "backups");
        mundo(gameDir, "Meu mundo");

        new BackupService().createSnapshot("Meu mundo", gameDir, backups);

        File[] copias = backups.listFiles();
        assertNotNull(copias);
        assertEquals(1, copias.length);
        assertTrue(copias[0].getName().startsWith("Meu mundo_"));
        assertEquals("dados", FileUtils.readString(new File(copias[0], "level.dat").toPath()));
    }

    @Test
    void guardaSoOsTresUltimos() throws IOException {
        File gameDir = tmp.resolve("perfil").toFile();
        File backups = new File(gameDir, "backups");
        mundo(gameDir, "Mundo");
        BackupService b = new BackupService();
        for (int i = 0; i < 5; i++) b.createSnapshot("Mundo", gameDir, backups);

        assertEquals(3, backups.listFiles().length);
    }

    @Test
    void recusaNomeQueSaiDaPastaSaves() {
        File gameDir = tmp.toFile();
        assertThrows(IllegalArgumentException.class,
                () -> new BackupService().createSnapshot("..", gameDir, new File(gameDir, "backups")));
        assertThrows(IllegalArgumentException.class,
                () -> new BackupService().createSnapshot("a/b", gameDir, new File(gameDir, "backups")));
    }
}
