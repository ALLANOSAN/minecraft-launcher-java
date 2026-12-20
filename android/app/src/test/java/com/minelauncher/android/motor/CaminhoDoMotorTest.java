package com.minelauncher.android.motor;

import org.junit.Test;

import java.io.File;

import static org.junit.Assert.assertEquals;

public class CaminhoDoMotorTest {

    @Test
    public void relativoAPastaDoMotor() {
        File home = new File("/sdcard/Android/data/pkg/files");
        assertEquals(".minecraft/profiles/Survival",
                CaminhoDoMotor.relativo(home, new File(home, ".minecraft/profiles/Survival")));
        assertEquals(".minecraft", CaminhoDoMotor.relativo(home, new File(home, ".minecraft")));
    }
}
