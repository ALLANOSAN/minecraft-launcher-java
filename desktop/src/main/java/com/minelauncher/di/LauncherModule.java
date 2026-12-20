package com.minelauncher.di;

import com.google.inject.AbstractModule;
import com.google.inject.Provides;
import com.google.inject.Singleton;
import com.minelauncher.core.CoreConfig;
import com.minelauncher.launcher.GameLauncher;
import com.minelauncher.launcher.VersionManager;
import com.minelauncher.mods.ModManager;
import com.minelauncher.profiles.BackupService;
import com.minelauncher.profiles.ProfileManager;
import com.minelauncher.settings.DesktopCoreConfig;
import com.minelauncher.settings.SettingsManager;
import com.minelauncher.skin.SkinManager;
import com.minelauncher.ui.services.*;
import com.minelauncher.ui.controllers.ModActions;

public class LauncherModule extends AbstractModule {
    @Override
    protected void configure() {
        bind(SettingsManager.class).toInstance(SettingsManager.getInstance());
        
        // Services/Managers needed for injection
        CoreConfig coreConfig = new DesktopCoreConfig();
        bind(CoreConfig.class).toInstance(coreConfig);
        bind(VersionManager.class).toInstance(new VersionManager(SettingsManager.getInstance().getBaseDir(), coreConfig));
        bind(ProfileManager.class).toInstance(new ProfileManager(SettingsManager.getInstance().getBaseDir()));
        bind(ModManager.class).toInstance(new ModManager(SettingsManager.getInstance().getBaseDir(), coreConfig));
        // ponytail: GameLauncher moved to @Provides below so it reuses the injected VersionManager
        // (was creating a second VersionManager via new)
        
        bind(BackupService.class).in(Singleton.class);
        // ponytail: DiscordService deleted — dead code stub, no dep in pom.xml
        bind(UpdateService.class).in(Singleton.class);
        bind(AuthService.class).in(Singleton.class);
        bind(VersionInstallationService.class).in(Singleton.class);
        bind(GameLaunchService.class).in(Singleton.class);
        bind(NavigationService.class).in(Singleton.class);
        bind(LauncherStateService.class).in(Singleton.class);
        bind(WindowService.class).in(Singleton.class);
        bind(ModActions.class).in(Singleton.class);
        bind(SkinManager.class).in(Singleton.class);
    }

    @Provides @Singleton
    GameLauncher provideGameLauncher(VersionManager versionManager) {
        return new GameLauncher(SettingsManager.getInstance().getBaseDir(), versionManager);
    }
}
