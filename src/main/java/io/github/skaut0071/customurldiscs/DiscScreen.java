package io.github.skaut0071.customurldiscs;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

public class DiscScreen extends Screen {
    private record DiscEntry(String id, String label, Item item, SoundEvent sound) {}

    private static List<DiscEntry> loadAllDiscs() {
        List<DiscEntry> list = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            if (!item.components().has(DataComponents.JUKEBOX_PLAYABLE)) continue;

            Identifier itemId = BuiltInRegistries.ITEM.getKey(item);
            if (!"minecraft".equals(itemId.getNamespace())) continue;

            String path = itemId.getPath();
            String discId = path.startsWith("music_disc_")
                    ? path.substring("music_disc_".length())
                    : path;

            String label = discId.replace('_', ' ');
            SoundEvent sound = BuiltInRegistries.SOUND_EVENT.getOptional(
                    Identifier.fromNamespaceAndPath("minecraft", "music_disc." + discId)
            ).orElse(null);

            list.add(new DiscEntry(discId, label, item, sound));
        }
        return list;
    }

    private static final int COLS = 8;
    private static final int SLOT_SIZE = 26;
    private static final int SLOT_GAP = 4;

    private final List<DiscEntry> discs;
    private final Map<String, Button> discButtons = new HashMap<>();

    private DiscEntry selectedDisc = null;
    private EditBox urlBox;
    private EditBox titleBox;
    private EditBox startBox;
    private EditBox endBox;

    private Button pasteButton;
    private Button fileButton;
    private Button normButton;
    private Button downloadButton;
    private Button previewButton;
    private Button resetSelectedButton;
    private Button resetAllButton;
    private Button exportButton;
    private Button updateYtDlpButton;
    private Button enablePackButton;
    private Button closeButton;

    private boolean isBusy = false;
    private boolean normalizeVolume = true;
    private float progress = 0f;
    private String statusText = "";

    private boolean hasYtDlp = false;
    private boolean hasFfmpeg = false;
    private boolean hasDeno = false;
    private boolean toolsChecked = false;

    private long confirmResetAllUntilMs = 0L;

    // Typed values kept while the consent screen is open (init() rebuilds the widgets)
    private String savedUrl, savedTitle, savedStart, savedEnd;

    /** Opens the consent notice if a download of yt-dlp would be needed. Returns true if it was opened. */
    private boolean askConsentIfNeeded(Runnable thenRun) {
        if (this.minecraft == null || !ToolManager.needsDownloadConsent()) return false;
        savedUrl = urlBox.getValue();
        savedTitle = titleBox.getValue();
        savedStart = startBox.getValue();
        savedEnd = endBox.getValue();
        this.minecraft.setScreenAndShow(new ConsentScreen(this, () -> {
            statusText = "§aAccepted. Click the button again to continue.";
            if (thenRun != null) thenRun.run();
        }));
        return true;
    }

    public DiscScreen() {
        super(Component.literal("CustomUrlDiscs"));
        DiscConfig.load();
        DiscUnlocks.load();
        this.discs = loadAllDiscs();
    }

    private void checkToolsAsync() {
        CompletableFuture.runAsync(() -> {
            boolean yt = ToolManager.isYtDlpAvailable();
            boolean ff = ToolManager.isFfmpegAvailable();
            boolean dn = ToolManager.isDenoAvailable();
            if (this.minecraft != null) {
                this.minecraft.execute(() -> {
                    this.hasYtDlp = yt;
                    this.hasFfmpeg = ff;
                    this.hasDeno = dn;
                    this.toolsChecked = true;
                });
            }
        });
    }

    private boolean isDiscUnlocked(DiscEntry entry) {
        return this.minecraft != null && DiscUnlocks.isUnlocked(this.minecraft, entry.id());
    }

    private Tooltip buildTooltip(DiscEntry entry) {
        if (!isDiscUnlocked(entry)) {
            return Tooltip.create(Component.literal("§c" + entry.label() + "\n§7[Locked - find this disc first]"));
        }
        if (DiscConfig.hasCustomUrl(entry.id())) {
            String title = DiscConfig.getTitle(entry.id());
            if (!title.isBlank()) {
                return Tooltip.create(Component.literal("§f" + entry.label() + "\n§a" + title));
            }
            return Tooltip.create(Component.literal("§f" + entry.label() + "\n§a[Custom]"));
        }
        return Tooltip.create(Component.literal("§f" + entry.label() + "\n§7[Default]"));
    }

    private void refreshTooltips() {
        for (DiscEntry entry : discs) {
            Button btn = discButtons.get(entry.id());
            if (btn != null) {
                btn.setTooltip(buildTooltip(entry));
                btn.active = !isBusy && isDiscUnlocked(entry);
            }
        }
    }

    @Override
    protected void init() {
        discButtons.clear();
        checkToolsAsync();

        int centerX = this.width / 2;
        int gridWidth = COLS * SLOT_SIZE + (COLS - 1) * SLOT_GAP;
        int gridStartX = centerX - gridWidth / 2;
        int gridStartY = 28;

        // Pravý horní roh - utility tlačítka
        updateYtDlpButton = Button.builder(Component.literal("Update yt-dlp"), btn -> startUpdateYtDlp())
                .bounds(this.width - 96, 6, 90, 18)
                .tooltip(Tooltip.create(Component.literal("Runs yt-dlp -U to fix YouTube errors")))
                .build();
        addRenderableWidget(updateYtDlpButton);

        exportButton = Button.builder(Component.literal("Export ZIP"), btn -> startExportZip())
                .bounds(this.width - 96, 26, 90, 18)
                .tooltip(Tooltip.create(Component.literal("Saves resourcepacks/CustomUrlDiscs-export.zip")))
                .build();
        addRenderableWidget(exportButton);

        // Mřížka disků
        for (int i = 0; i < discs.size(); i++) {
            DiscEntry entry = discs.get(i);
            int col = i % COLS;
            int row = i / COLS;
            int x = gridStartX + col * (SLOT_SIZE + SLOT_GAP);
            int y = gridStartY + row * (SLOT_SIZE + SLOT_GAP);

            boolean unlocked = isDiscUnlocked(entry);
            Button slotBtn = Button.builder(Component.empty(), btn -> selectDisc(entry))
                    .bounds(x, y, SLOT_SIZE, SLOT_SIZE)
                    .tooltip(buildTooltip(entry))
                    .build();
            slotBtn.active = unlocked;
            addRenderableWidget(slotBtn);
            discButtons.put(entry.id(), slotBtn);
        }

        int rows = Math.max(1, (int) Math.ceil(discs.size() / (double) COLS));
        int row1Y = gridStartY + rows * (SLOT_SIZE + SLOT_GAP) + 17;

        // Řádek 1: URL + Paste + File
        urlBox = new EditBox(this.font, centerX - 155, row1Y, 214, 18, Component.literal("URL"));
        urlBox.setMaxLength(512);
        urlBox.setHint(Component.literal("YouTube URL or local file path..."));
        urlBox.setValue(selectedDisc != null ? DiscConfig.getUrl(selectedDisc.id()) : "");
        addRenderableWidget(urlBox);

        pasteButton = Button.builder(Component.literal("Paste"), btn -> pasteFromClipboard())
                .bounds(centerX + 63, row1Y, 44, 18)
                .tooltip(Tooltip.create(Component.literal("Paste from clipboard")))
                .build();
        addRenderableWidget(pasteButton);

        fileButton = Button.builder(Component.literal("File..."), btn -> openFilePicker())
                .bounds(centerX + 111, row1Y, 44, 18)
                .tooltip(Tooltip.create(Component.literal("Pick a local .mp3, .wav, .ogg, .flac, or .m4a")))
                .build();
        addRenderableWidget(fileButton);

        // Řádek 2: Custom name + Start + End + Loudnorm
        int row2Y = row1Y + 21;
        titleBox = new EditBox(this.font, centerX - 155, row2Y, 150, 18, Component.literal("Title"));
        titleBox.setMaxLength(120);
        titleBox.setHint(Component.literal("Custom name (optional)"));
        titleBox.setValue(selectedDisc != null ? DiscConfig.getTitle(selectedDisc.id()) : "");
        addRenderableWidget(titleBox);

        startBox = new EditBox(this.font, centerX - 1, row2Y, 46, 18, Component.literal("Start"));
        startBox.setMaxLength(12);
        startBox.setHint(Component.literal("0:00"));
        startBox.setTooltip(Tooltip.create(Component.literal("Optional start time (e.g. 0:32)")));
        startBox.setValue(selectedDisc != null ? DiscConfig.getStart(selectedDisc.id()) : "");
        addRenderableWidget(startBox);

        endBox = new EditBox(this.font, centerX + 49, row2Y, 46, 18, Component.literal("End"));
        endBox.setMaxLength(12);
        endBox.setHint(Component.literal("End"));
        endBox.setTooltip(Tooltip.create(Component.literal("Optional end time (e.g. 2:15)")));
        endBox.setValue(selectedDisc != null ? DiscConfig.getEnd(selectedDisc.id()) : "");
        addRenderableWidget(endBox);

        normButton = Button.builder(Component.literal(getNormLabel()), btn -> {
                    normalizeVolume = !normalizeVolume;
                    btn.setMessage(Component.literal(getNormLabel()));
                })
                .bounds(centerX + 99, row2Y, 56, 18)
                .tooltip(Tooltip.create(Component.literal("Normalize loudness with ffmpeg loudnorm")))
                .build();
        addRenderableWidget(normButton);

        // Řádek 3: Download & Apply + Play/Stop + Reset Disc + Reset All
        int row3Y = row2Y + 22;
        downloadButton = Button.builder(Component.literal("Download & Apply"), btn -> startDownload())
                .bounds(centerX - 155, row3Y, 118, 20)
                .build();
        addRenderableWidget(downloadButton);

        previewButton = Button.builder(Component.literal(getPreviewLabel()), btn -> togglePreview())
                .bounds(centerX - 33, row3Y, 58, 20)
                .tooltip(Tooltip.create(Component.literal("Play in background (requires Jukebox or Note Block in inventory)")))
                .build();
        addRenderableWidget(previewButton);

        resetSelectedButton = Button.builder(Component.literal("Reset Disc"), btn -> startResetSelected())
                .bounds(centerX + 29, row3Y, 62, 20)
                .build();
        addRenderableWidget(resetSelectedButton);

        resetAllButton = Button.builder(Component.literal("Reset All"), btn -> handleResetAllClick())
                .bounds(centerX + 95, row3Y, 60, 20)
                .build();
        addRenderableWidget(resetAllButton);

        // Spodní řádek
        int bottomY = row3Y + 50;
        boolean packEnabled = DiscDownloader.isPackEnabled();
        if (!packEnabled) {
            enablePackButton = Button.builder(Component.literal("§eEnable Pack"), btn -> {
                        DiscDownloader.enablePackAndReload();
                        statusText = "§aEnabled CustomUrlDiscs resource pack!";
                        btn.active = false;
                        btn.visible = false;
                    })
                    .bounds(centerX - 96, bottomY, 92, 20)
                    .tooltip(Tooltip.create(Component.literal("CustomUrlDiscs pack is disabled! Click to enable.")))
                    .build();
            addRenderableWidget(enablePackButton);

            closeButton = Button.builder(Component.literal("Close"), btn -> onClose())
                    .bounds(centerX + 4, bottomY, 92, 20)
                    .build();
        } else {
            enablePackButton = null;
            closeButton = Button.builder(Component.literal("Close"), btn -> onClose())
                    .bounds(centerX - 45, bottomY, 90, 20)
                    .build();
        }
        addRenderableWidget(closeButton);

        if (savedUrl != null) {
            urlBox.setValue(savedUrl);
            titleBox.setValue(savedTitle);
            startBox.setValue(savedStart);
            endBox.setValue(savedEnd);
            savedUrl = savedTitle = savedStart = savedEnd = null;
        }

        updateButtonsActive();
        updateIdleStatus();
    }

    private String getNormLabel() {
        return normalizeVolume ? "§aNorm: ON" : "§7Norm: OFF";
    }

    private String getPreviewLabel() {
        if (selectedDisc != null && DiscPlayer.isPlayingDisc(selectedDisc.id())) {
            return "§cStop";
        }
        if (DiscPlayer.isPlaying() && selectedDisc == null) {
            return "§cStop";
        }
        return "Play";
    }

    private void selectDisc(DiscEntry entry) {
        if (isBusy || !isDiscUnlocked(entry)) return;
        this.selectedDisc = entry;
        if (urlBox != null) urlBox.setValue(DiscConfig.getUrl(entry.id()));
        if (titleBox != null) titleBox.setValue(DiscConfig.getTitle(entry.id()));
        if (startBox != null) startBox.setValue(DiscConfig.getStart(entry.id()));
        if (endBox != null) endBox.setValue(DiscConfig.getEnd(entry.id()));
        if (urlBox != null) setFocused(urlBox);
        confirmResetAllUntilMs = 0L;
        if (resetAllButton != null) resetAllButton.setMessage(Component.literal("Reset All"));
        progress = 0f;
        updateButtonsActive();
        updateIdleStatus();
    }

    private void pasteFromClipboard() {
        if (isBusy || selectedDisc == null || this.minecraft == null) return;
        String clip = this.minecraft.keyboardHandler.getClipboard();
        if (clip != null && !clip.isBlank()) {
            urlBox.setValue(clip.trim());
            statusText = "§aPasted from clipboard.";
        }
    }

    private void openFilePicker() {
        if (isBusy || selectedDisc == null) return;
        statusText = "§eOpening file picker...";
        CompletableFuture.runAsync(() -> {
            String picked = ToolManager.pickLocalAudioFile();
            if (this.minecraft != null) {
                this.minecraft.execute(() -> {
                    if (picked != null && !picked.isBlank()) {
                        urlBox.setValue(picked);
                        statusText = "§aSelected local file. Click Download & Apply.";
                    } else {
                        updateIdleStatus();
                    }
                });
            }
        });
    }

    private void togglePreview() {
        if (this.minecraft == null) return;

        // Pokud hraje aktuálně vybraný disk (nebo nic není vybrané a něco hraje), zastavit
        if ((selectedDisc != null && DiscPlayer.isPlayingDisc(selectedDisc.id()))
                || (selectedDisc == null && DiscPlayer.isPlaying())) {
            DiscPlayer.stop(this.minecraft);
            statusText = "§7Playback stopped.";
            updateButtonsActive();
            return;
        }

        if (selectedDisc == null || selectedDisc.sound() == null) return;

        if (!DiscPlayer.hasPortablePlayer(this.minecraft)) {
            statusText = "§cNeed a Jukebox or Note Block in inventory to play!";
            return;
        }

        DiscPlayer.play(this.minecraft, selectedDisc.id(), selectedDisc.sound());
        statusText = "§bPlaying '" + selectedDisc.label() + "' in background.";
        updateButtonsActive();
    }

    private void updateIdleStatus() {
        if (selectedDisc == null) {
            if (DiscPlayer.isPlaying()) {
                statusText = "§bPlaying '" + DiscPlayer.getCurrentDiscId() + "' in background.";
            } else {
                statusText = "§7Click an unlocked music disc above to select it.";
            }
            return;
        }
        if (DiscConfig.hasCustomUrl(selectedDisc.id())) {
            String title = DiscConfig.getTitle(selectedDisc.id());
            statusText = !title.isBlank() ? "§a" + title : "§aCustom URL set for '" + selectedDisc.label() + "'.";
        } else {
            statusText = "§7Using default vanilla song for '" + selectedDisc.label() + "'.";
        }
    }

    private void setBusy(boolean busy) {
        this.isBusy = busy;
        updateButtonsActive();
        refreshTooltips();
    }

    private void updateButtonsActive() {
        Minecraft mc = this.minecraft;
        boolean hasSelection = selectedDisc != null;
        boolean canPlay = mc != null && DiscPlayer.hasPortablePlayer(mc);

        if (downloadButton != null) downloadButton.active = !isBusy && hasSelection;
        if (previewButton != null) {
            previewButton.setMessage(Component.literal(getPreviewLabel()));
            boolean isCurrentlyPlaying = DiscPlayer.isPlaying();
            previewButton.active = (isCurrentlyPlaying && !hasSelection)
                    || (hasSelection && selectedDisc.sound() != null && (canPlay || DiscPlayer.isPlayingDisc(selectedDisc.id())));
        }
        if (pasteButton != null) pasteButton.active = !isBusy && hasSelection;
        if (fileButton != null) fileButton.active = !isBusy && hasSelection;
        if (normButton != null) normButton.active = !isBusy;
        if (resetSelectedButton != null) resetSelectedButton.active = !isBusy && hasSelection && DiscConfig.hasCustomUrl(selectedDisc.id());
        if (resetAllButton != null) resetAllButton.active = !isBusy;
        if (exportButton != null) exportButton.active = !isBusy;
        if (updateYtDlpButton != null) updateYtDlpButton.active = !isBusy;
        if (closeButton != null) closeButton.active = !isBusy;
        if (urlBox != null) urlBox.setEditable(!isBusy && hasSelection);
        if (titleBox != null) titleBox.setEditable(!isBusy && hasSelection);
        if (startBox != null) startBox.setEditable(!isBusy && hasSelection);
        if (endBox != null) endBox.setEditable(!isBusy && hasSelection);
    }

    private void startDownload() {
        if (selectedDisc == null) return;
        String source = urlBox.getValue().trim();
        if (source.isEmpty()) {
            statusText = "§cPlease paste a URL or pick a local file.";
            return;
        }
        if (!DiscDownloader.isLocalFilePath(source) && askConsentIfNeeded(null)) return;

        if (this.minecraft != null && DiscPlayer.isPlayingDisc(selectedDisc.id())) {
            DiscPlayer.stop(this.minecraft);
        }

        setBusy(true);
        progress = 0.02f;
        statusText = "§eStarting...";

        DiscEntry target = selectedDisc;
        String customTitle = titleBox.getValue().trim();
        String start = startBox.getValue().trim();
        String end = endBox.getValue().trim();

        DiscDownloader.downloadAndReplace(
                target.id(),
                source,
                customTitle,
                start,
                end,
                normalizeVolume,
                status -> this.minecraft.execute(() -> statusText = status),
                p -> this.minecraft.execute(() -> progress = p),
                done -> this.minecraft.execute(() -> {
                    setBusy(false);
                    checkToolsAsync();
                    if (done && selectedDisc == target) {
                        urlBox.setValue(DiscConfig.getUrl(target.id()));
                        titleBox.setValue(DiscConfig.getTitle(target.id()));
                        startBox.setValue(DiscConfig.getStart(target.id()));
                        endBox.setValue(DiscConfig.getEnd(target.id()));
                    }
                })
        );
    }

    private void startResetSelected() {
        if (selectedDisc == null) return;
        if (this.minecraft != null && DiscPlayer.isPlayingDisc(selectedDisc.id())) {
            DiscPlayer.stop(this.minecraft);
        }
        setBusy(true);
        progress = 0.5f;
        DiscDownloader.resetDisc(
                selectedDisc.id(),
                status -> this.minecraft.execute(() -> statusText = status),
                done -> this.minecraft.execute(() -> {
                    progress = 0f;
                    urlBox.setValue("");
                    titleBox.setValue("");
                    startBox.setValue("");
                    endBox.setValue("");
                    setBusy(false);
                })
        );
    }

    private void handleResetAllClick() {
        long now = System.currentTimeMillis();
        if (now > confirmResetAllUntilMs) {
            confirmResetAllUntilMs = now + 4000L;
            resetAllButton.setMessage(Component.literal("§cConfirm?"));
            statusText = "§cClick 'Confirm?' again within 4s to reset ALL discs.";
            return;
        }
        confirmResetAllUntilMs = 0L;
        resetAllButton.setMessage(Component.literal("Reset All"));
        if (this.minecraft != null) {
            DiscPlayer.stop(this.minecraft);
        }
        setBusy(true);
        progress = 0.5f;
        DiscDownloader.resetAll(
                status -> this.minecraft.execute(() -> statusText = status),
                done -> this.minecraft.execute(() -> {
                    progress = 0f;
                    urlBox.setValue("");
                    titleBox.setValue("");
                    startBox.setValue("");
                    endBox.setValue("");
                    setBusy(false);
                })
        );
    }

    private void startExportZip() {
        setBusy(true);
        progress = 0.4f;
        DiscDownloader.exportPackZip(
                status -> this.minecraft.execute(() -> statusText = status),
                done -> this.minecraft.execute(() -> {
                    progress = done ? 1.0f : 0f;
                    setBusy(false);
                })
        );
    }

    private void startUpdateYtDlp() {
        if (askConsentIfNeeded(null)) return;
        setBusy(true);
        progress = 0.3f;
        CompletableFuture.runAsync(() -> {
            String result;
            try {
                result = ToolManager.updateYtDlp(status -> this.minecraft.execute(() -> statusText = status));
            } catch (Exception e) {
                result = "§cUpdate failed: " + e.getMessage();
            }
            String finalResult = result;
            this.minecraft.execute(() -> {
                statusText = finalResult;
                progress = 0f;
                setBusy(false);
                checkToolsAsync();
            });
        });
    }

    private void drawInnerBorder(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int color) {
        graphics.fill(x, y, x + w, y + 1, color);
        graphics.fill(x, y + h - 1, x + w, y + h, color);
        graphics.fill(x, y, x + 1, y + h, color);
        graphics.fill(x + w - 1, y, x + w, y + h, color);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        if (confirmResetAllUntilMs > 0L && System.currentTimeMillis() > confirmResetAllUntilMs) {
            confirmResetAllUntilMs = 0L;
            if (resetAllButton != null) resetAllButton.setMessage(Component.literal("Reset All"));
        }

        super.extractRenderState(graphics, mouseX, mouseY, partialTick);

        int centerX = this.width / 2;
        int gridWidth = COLS * SLOT_SIZE + (COLS - 1) * SLOT_GAP;
        int gridStartX = centerX - gridWidth / 2;
        int gridStartY = 28;

        graphics.centeredText(this.font, this.title, centerX, 11, 0xFFFFFFFF);

        // Stav nástrojů vlevo nahoře
        if (toolsChecked) {
            String tools = (hasYtDlp ? "§a●" : "§c●") + "§7 yt-dlp  "
                    + (hasFfmpeg ? "§a●" : "§c●") + "§7 ffmpeg  "
                    + (hasDeno ? "§a●" : "§c●") + "§7 deno";
            graphics.text(this.font, tools, 8, 10, 0xFFFFFFFF);
        } else {
            graphics.text(this.font, "§7Checking tools...", 8, 10, 0xFFAAAAAA);
        }

        // Vykreslení ikon disků + stavového zabarvení
        for (int i = 0; i < discs.size(); i++) {
            DiscEntry entry = discs.get(i);
            int col = i % COLS;
            int row = i / COLS;
            int x = gridStartX + col * (SLOT_SIZE + SLOT_GAP);
            int y = gridStartY + row * (SLOT_SIZE + SLOT_GAP);

            boolean unlocked = isDiscUnlocked(entry);
            boolean isSelected = selectedDisc != null && entry.id().equals(selectedDisc.id());
            boolean isCustom = DiscConfig.hasCustomUrl(entry.id());

            int innerX = x + 2;
            int innerY = y + 2;
            int innerW = SLOT_SIZE - 4;
            int innerH = SLOT_SIZE - 4;

            if (!unlocked) {
                graphics.fill(innerX, innerY, innerX + innerW, innerY + innerH, 0xAA111111);
            } else if (isSelected && isCustom) {
                graphics.fill(innerX, innerY, innerX + innerW, innerY + innerH, 0x5555FF55);
                drawInnerBorder(graphics, innerX, innerY, innerW, innerH, 0xFFFFD700);
            } else if (isSelected) {
                graphics.fill(innerX, innerY, innerX + innerW, innerY + innerH, 0x55FFD700);
                drawInnerBorder(graphics, innerX, innerY, innerW, innerH, 0xFFFFD700);
            } else if (isCustom) {
                graphics.fill(innerX, innerY, innerX + innerW, innerY + innerH, 0x4455FF55);
                drawInnerBorder(graphics, innerX, innerY, innerW, innerH, 0xCC55FF55);
            }

            graphics.item(new ItemStack(entry.item()), x + 5, y + 5);

            if (!unlocked) {
                graphics.fill(innerX, innerY, innerX + innerW, innerY + innerH, 0x88000000);
            }
        }

        int rows = Math.max(1, (int) Math.ceil(discs.size() / (double) COLS));
        int infoY = gridStartY + rows * (SLOT_SIZE + SLOT_GAP) + 5;

        if (selectedDisc == null) {
            boolean hasPlayer = this.minecraft != null && DiscPlayer.hasPortablePlayer(this.minecraft);
            String hint = hasPlayer ? "§7No disc selected" : "§7No disc selected §8(need Jukebox/Note Block to play)";
            graphics.centeredText(this.font, hint, centerX, infoY, 0xFFAAAAAA);
        } else {
            String title = DiscConfig.getTitle(selectedDisc.id());
            String stateTag;
            if (DiscConfig.hasCustomUrl(selectedDisc.id())) {
                stateTag = title.isBlank() ? " §a[Custom]" : " §a[Custom: " + title + "]";
            } else {
                stateTag = " §7[Default]";
            }
            graphics.centeredText(this.font, "Disc: §f" + selectedDisc.label() + stateTag, centerX, infoY, 0xFFFFFFFF);
        }

        // Progress bar
        int barX = centerX - 155;
        int barY = infoY + 78;
        int barW = 310;
        int barH = 8;
        graphics.fill(barX, barY, barX + barW, barY + barH, 0xFF222222);
        if (progress > 0f) {
            int filled = (int) (barW * Math.min(1f, progress));
            int color = progress >= 1f ? 0xFF55FF55 : 0xFF33AAFF;
            graphics.fill(barX + 1, barY + 1, barX + Math.max(2, filled - 1), barY + barH - 1, color);
        }

        graphics.centeredText(this.font, statusText, centerX, barY + 10, 0xFFDDDDDD);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return !isBusy;
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }
}