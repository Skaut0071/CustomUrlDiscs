package io.github.skaut0071.customurldiscs;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Shown before the mod downloads any external program for the first time.
 * Nothing is downloaded until the user explicitly accepts.
 */
public class ConsentScreen extends Screen {
    private static final List<String> LINES = List.of(
            "§eThis mod needs to download an external program.",
            "",
            "§fWhat: §7yt-dlp (open source), a tool that downloads audio from URLs.",
            "§fFrom: §7https://github.com/yt-dlp/yt-dlp/releases",
            "§fSaved to: §7<game folder>/customurldiscs/bin",
            "",
            "§7ffmpeg (and optionally deno) are NOT downloaded by this mod.",
            "§7Install them yourself if you want to convert or normalize audio.",
            "",
            "§cYou are responsible for the audio you download.",
            "§7Follow copyright law and the terms of the websites you use.",
            "§7The mod is provided \"as is\" under the MIT license, without warranty.",
            "",
            "§7Declining is fine: local audio files still work, URLs will not."
    );

    private final Screen parent;
    private final Runnable onAccept;

    public ConsentScreen(Screen parent, Runnable onAccept) {
        super(Component.literal("External download notice"));
        this.parent = parent;
        this.onAccept = onAccept;
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int y = Math.min(this.height - 30, 40 + LINES.size() * 11 + 14);
        addRenderableWidget(Button.builder(Component.literal("§aAccept & download"), b -> {
                    ToolManager.saveConsent();
                    close();
                    onAccept.run();
                })
                .bounds(cx - 154, y, 150, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Decline (local only)"), b -> close())
                .bounds(cx + 4, y, 150, 20).build());
    }

    private void close() {
        if (this.minecraft != null) this.minecraft.setScreenAndShow(parent);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        int cx = this.width / 2;
        graphics.centeredText(this.font, this.title, cx, 18, 0xFFFFFFFF);
        int y = 40;
        for (String line : LINES) {
            graphics.centeredText(this.font, line, cx, y, 0xFFDDDDDD);
            y += 11;
        }
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return true;
    }

    @Override
    public void onClose() {
        close();
    }
}
