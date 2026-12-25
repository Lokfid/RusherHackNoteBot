package org.lokfid;

import org.rusherhack.client.api.RusherHackAPI;
import org.rusherhack.client.api.plugin.Plugin;

/**
 * @author Lokfid
 */
public class NoteBotPlugin extends Plugin {
    @Override
    public void onLoad() {
        this.getLogger().info("NoteBot loaded!");

        NoteBotModule noteBotModule = new NoteBotModule();
        RusherHackAPI.getModuleManager().registerFeature(noteBotModule);
    }

    @Override
    public void onUnload() {
        this.getLogger().info("NoteBot unloaded!");
    }
}
