package kr.ultrasmod.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Locale;
import javax.swing.JFileChooser;
import javax.swing.filechooser.FileNameExtensionFilter;

/** Per-canvas pixel editor. Every placed flag/banner owns a separate texture slot. */
public class FlagArtScreen extends Screen {
    private static final int PIXELS_PER_BLOCK = 32;
    private static final int MAX_PIXEL_SIZE = 8;
    private static final int CLOTH_FRAME_COUNT = 16;
    private static final int[] COLORS = {
            0xFFFFFFFF, 0xFF111111, 0xFF168A45, 0xFF0D4A2B,
            0xFF1769AA, 0xFF4FC3F7, 0xFFC62828, 0xFFF4C430,
            0xFF7B3FA1, 0xFFE87519, 0xFF8D8D8D, 0xFF4A2920
    };
    private final boolean banner;
    private final int designId;
    private final BlockPos targetPos;
    private final int canvasWidth;
    private final int canvasHeight;
    private final int[][] pixels;
    private int selectedColor;
    private int canvasX, canvasY, pixelSize, paletteY;
    private boolean bucketTool, backgroundMode, textTool;
    private String textInput = "";
    private int textSize = 20;
    private TextFieldWidget textField;
    private TextFieldWidget designNameField;
    private String statusMessage = "사진을 이 화면으로 끌어 놓아도 도안에 적용됩니다.";

    public FlagArtScreen(boolean banner, int designId, BlockPos targetPos) {
        super(Text.literal(banner ? "응원 걸개 그림판" : "응원 깃발 그림판"));
        this.banner = banner;
        this.designId = Math.floorMod(designId, 64);
        this.targetPos = targetPos.toImmutable();
        this.canvasWidth = (banner ? 12 : 3) * PIXELS_PER_BLOCK;
        this.canvasHeight = (banner ? 3 : 3) * PIXELS_PER_BLOCK;
        this.pixels = new int[canvasHeight][canvasWidth];
        for (int y = 0; y < canvasHeight; y++) java.util.Arrays.fill(pixels[y], COLORS[0]);
        loadExistingDesign();
    }

    @Override
    protected void init() {
        int horizontalFit = Math.max(3, (width - 40) / canvasWidth);
        int verticalFit = Math.max(3, (height - 230) / canvasHeight);
        pixelSize = Math.max(3, Math.min(MAX_PIXEL_SIZE, Math.min(horizontalFit, verticalFit)));
        canvasX = (width - canvasWidth * pixelSize) / 2;
        canvasY = 48;
        paletteY = canvasY + canvasHeight * pixelSize + 10;

        int toolStart = width / 2 - 217;
        addDrawableChild(ButtonWidget.builder(Text.literal("붓"), button -> {
            bucketTool = false; backgroundMode = false; textTool = false;
        }).dimensions(toolStart, paletteY + 23, 52, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("채우기"), button -> {
            bucketTool = !bucketTool; backgroundMode = false; textTool = false;
            button.setMessage(Text.literal(bucketTool ? "채우기 ON" : "채우기"));
        }).dimensions(toolStart + 57, paletteY + 23, 72, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("배경색"), button -> {
            backgroundMode = !backgroundMode; bucketTool = false; textTool = false;
            button.setMessage(Text.literal(backgroundMode ? "배경색 선택 중" : "배경색"));
        }).dimensions(toolStart + 134, paletteY + 23, 72, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("글씨 도구"), button -> {
            textTool = !textTool; bucketTool = false; backgroundMode = false;
            button.setMessage(Text.literal(textTool ? "글씨 ON" : "글씨 도구"));
        }).dimensions(toolStart + 211, paletteY + 23, 78, 20).build());

        textField = new TextFieldWidget(textRenderer, width / 2 - 145, paletteY + 50,
                250, 20, Text.literal("걸개 글씨 입력"));
        textField.setMaxLength(32);
        textField.setPlaceholder(Text.literal("한글·영문·띄어쓰기"));
        textField.setText(textInput);
        textField.setChangedListener(value -> textInput = value);
        addDrawableChild(textField);
        addDrawableChild(ButtonWidget.builder(Text.literal("A−"), button -> {
            textSize = Math.max(6, textSize - 1);
        }).dimensions(width / 2 + 111, paletteY + 50, 28, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("A+"), button -> {
            textSize = Math.min(36, textSize + 1);
        }).dimensions(width / 2 + 143, paletteY + 50, 28, 20).build());

        designNameField = new TextFieldWidget(textRenderer, width / 2 - 145,
                Math.min(paletteY + 98, height - 58), 290, 20, Text.literal("도안 이름"));
        designNameField.setMaxLength(48);
        designNameField.setPlaceholder(Text.literal("저장할 도안 이름 (예: 전북 응원기)"));
        addDrawableChild(designNameField);

        int actionY = height - 28;
        int actionStart = width / 2 - 190;
        addDrawableChild(ButtonWidget.builder(Text.literal("도안 저장"), button -> saveDesign())
                .dimensions(actionStart, actionY, 88, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("저장 도안 열기"), button -> openSavedDesign())
                .dimensions(actionStart + 93, actionY, 100, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("사진 불러오기"), button -> openImageChooser())
                .dimensions(actionStart + 198, actionY, 100, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("전체 지우기"), button -> clearCanvas())
                .dimensions(actionStart + 303, actionY, 88, 20).build());
    }


    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        String ratio = banner ? "12×3 블록 · 384×96 도트" : "3×3 블록 · 96×96 도트";
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 17, 0xFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer, ratio + " · 개별 디자인 " + (designId + 1) + "/64",
                width / 2, 31, 0xD0D0D0);
        for (int y = 0; y < canvasHeight; y++) {
            for (int x = 0; x < canvasWidth; x++) {
                int left = canvasX + x * pixelSize, top = canvasY + y * pixelSize;
                context.fill(left, top, left + pixelSize, top + pixelSize, pixels[y][x]);
                context.fill(left, top, left + pixelSize, top + 1, 0x66303030);
                context.fill(left, top, left + 1, top + pixelSize, 0x66303030);
            }
        }
        int startX = width / 2 - COLORS.length * 10;
        for (int i = 0; i < COLORS.length; i++) {
            int x = startX + i * 20;
            context.fill(x, paletteY, x + 16, paletteY + 16, COLORS[i]);
            if (i == selectedColor) {
                context.fill(x - 2, paletteY - 2, x + 18, paletteY, 0xFFFFFF00);
                context.fill(x - 2, paletteY + 16, x + 18, paletteY + 18, 0xFFFFFF00);
                context.fill(x - 2, paletteY, x, paletteY + 16, 0xFFFFFF00);
                context.fill(x + 16, paletteY, x + 18, paletteY + 16, 0xFFFFFF00);
            }
        }
        String mode = textTool
                ? "입력창의 글씨를 캔버스에 찍으세요 · 글씨 크기 " + textSize
                : backgroundMode ? "팔레트에서 배경색을 선택하세요"
                : bucketTool ? "채울 영역을 클릭하세요" : "마우스로 그리거나 PNG/JPG 사진을 끌어 놓으세요";
        context.drawCenteredTextWithShadow(textRenderer, mode, width / 2, paletteY + 75, 0xFFFFFF);
        if (!statusMessage.isEmpty()) {
            context.drawCenteredTextWithShadow(textRenderer, statusMessage, width / 2,
                    Math.min(paletteY + 88, height - 40), 0xFFDA7A);
        }
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);
        if (paintAt(mouseX, mouseY, true)) return true;
        int startX = width / 2 - COLORS.length * 10;
        if (mouseY >= paletteY && mouseY < paletteY + 16) {
            int index = ((int) mouseX - startX) / 20;
            if (index >= 0 && index < COLORS.length) {
                selectedColor = index;
                if (backgroundMode) {
                    for (int y = 0; y < canvasHeight; y++) java.util.Arrays.fill(pixels[y], COLORS[index]);
                    backgroundMode = false;
                }
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (button == 0 && !bucketTool && !backgroundMode && paintAt(mouseX, mouseY, false)) return true;
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    private boolean paintAt(double mouseX, double mouseY, boolean allowBucket) {
        int x = (int) mouseX - canvasX, y = (int) mouseY - canvasY;
        int renderedWidth = canvasWidth * pixelSize, renderedHeight = canvasHeight * pixelSize;
        if (x < 0 || y < 0 || x >= renderedWidth || y >= renderedHeight) return false;
        if (backgroundMode) return true;
        int px = x / pixelSize, py = y / pixelSize;
        if (textTool) {
            if (allowBucket) stampText(px, py);
        } else if (bucketTool && allowBucket) floodFill(px, py, COLORS[selectedColor]);
        else if (!bucketTool) pixels[py][px] = COLORS[selectedColor];
        return true;
    }

    @Override
    public void onFilesDropped(List<Path> paths) {
        if (paths == null || paths.isEmpty()) return;
        for (Path path : paths) {
            if (importImage(path)) return;
        }
    }

    private void openImageChooser() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("깃발에 넣을 사진 선택");
        chooser.setFileFilter(new FileNameExtensionFilter("이미지 파일 (PNG, JPG, JPEG, BMP)",
                "png", "jpg", "jpeg", "bmp"));
        chooser.setAcceptAllFileFilterUsed(false);
        if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
            importImage(chooser.getSelectedFile().toPath());
        }
    }

    private void openSavedDesign() {
        try {
            Path directory = savedDesignDirectory();
            Files.createDirectories(directory);
            JFileChooser chooser = new JFileChooser(directory.toFile());
            chooser.setDialogTitle("저장한 도안 불러오기");
            chooser.setFileFilter(new FileNameExtensionFilter("PNG 도안", "png"));
            chooser.setAcceptAllFileFilterUsed(false);
            if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                importImage(chooser.getSelectedFile().toPath());
                String fileName = chooser.getSelectedFile().getName();
                int dot = fileName.lastIndexOf('.');
                designNameField.setText(dot > 0 ? fileName.substring(0, dot) : fileName);
            }
        } catch (IOException exception) {
            statusMessage = "저장 도안 폴더를 열지 못했습니다: " + exception.getMessage();
        }
    }

    private boolean importImage(Path path) {
        try {
            if (path == null || !Files.isRegularFile(path)) return false;
            String fileName = path.getFileName().toString().toLowerCase(Locale.ROOT);
            if (!(fileName.endsWith(".png") || fileName.endsWith(".jpg")
                    || fileName.endsWith(".jpeg") || fileName.endsWith(".bmp"))) return false;
            BufferedImage source = ImageIO.read(path.toFile());
            if (source == null) {
                statusMessage = "이미지 파일을 읽을 수 없습니다.";
                return false;
            }
            if ((long) source.getWidth() * source.getHeight() > 60_000_000L) {
                statusMessage = "이미지가 너무 큽니다. 6000만 픽셀 이하 파일을 선택하세요.";
                return false;
            }

            double scale = Math.max(canvasWidth / (double) source.getWidth(),
                    canvasHeight / (double) source.getHeight());
            int scaledWidth = Math.max(canvasWidth, (int) Math.ceil(source.getWidth() * scale));
            int scaledHeight = Math.max(canvasHeight, (int) Math.ceil(source.getHeight() * scale));
            BufferedImage scaled = new BufferedImage(scaledWidth, scaledHeight, BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = scaled.createGraphics();
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.drawImage(source, 0, 0, scaledWidth, scaledHeight, null);
            graphics.dispose();

            int cropX = Math.max(0, (scaledWidth - canvasWidth) / 2);
            int cropY = Math.max(0, (scaledHeight - canvasHeight) / 2);
            for (int y = 0; y < canvasHeight; y++) {
                for (int x = 0; x < canvasWidth; x++) {
                    pixels[y][x] = scaled.getRGB(cropX + x, cropY + y);
                }
            }
            statusMessage = "사진 적용 완료: " + path.getFileName();
            if (designNameField != null && designNameField.getText().isBlank()) {
                String base = path.getFileName().toString();
                int dot = base.lastIndexOf('.');
                designNameField.setText(dot > 0 ? base.substring(0, dot) : base);
            }
            return true;
        } catch (IOException | RuntimeException exception) {
            statusMessage = "사진 불러오기 실패: " + exception.getMessage();
            return false;
        }
    }

    private Path savedDesignDirectory() {
        return FabricLoader.getInstance().getConfigDir().resolve("ultrasmod/designs");
    }

    private void floodFill(int startX, int startY, int replacement) {
        int target = pixels[startY][startX];
        if (target == replacement) return;
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        queue.add(startY * canvasWidth + startX);
        while (!queue.isEmpty()) {
            int point = queue.removeFirst(), x = point % canvasWidth, y = point / canvasWidth;
            if (pixels[y][x] != target) continue;
            pixels[y][x] = replacement;
            if (x > 0 && pixels[y][x - 1] == target) queue.add(y * canvasWidth + x - 1);
            if (x + 1 < canvasWidth && pixels[y][x + 1] == target) queue.add(y * canvasWidth + x + 1);
            if (y > 0 && pixels[y - 1][x] == target) queue.add((y - 1) * canvasWidth + x);
            if (y + 1 < canvasHeight && pixels[y + 1][x] == target) queue.add((y + 1) * canvasWidth + x);
        }
    }

    private void stampText(int x, int y) {
        if (textInput.isEmpty()) return;
        BufferedImage overlay = new BufferedImage(canvasWidth, canvasHeight, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = overlay.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
        graphics.setFont(new Font(Font.DIALOG, Font.BOLD, textSize));
        graphics.setColor(new Color(COLORS[selectedColor], true));
        graphics.drawString(textInput, x, Math.min(canvasHeight - 1, y + textSize - 1));
        graphics.dispose();

        for (int py = 0; py < canvasHeight; py++) {
            for (int px = 0; px < canvasWidth; px++) {
                int color = overlay.getRGB(px, py);
                if ((color >>> 24) != 0) pixels[py][px] = color;
            }
        }
    }

    private void clearCanvas() {
        for (int y = 0; y < canvasHeight; y++) java.util.Arrays.fill(pixels[y], COLORS[0]);
    }

    private Path textureDirectory() {
        return FabricLoader.getInstance().getGameDir()
                .resolve("resourcepacks/UltrasMod_Custom_Art/assets/ultrasmod/textures/block");
    }

    private String textureName() {
        if (!banner) {
            return "flag_cloth_custom_" + Long.toUnsignedString(targetPos.asLong(), 16);
        }
        return "banner_cloth_" + String.format(java.util.Locale.ROOT, "%02d", designId);
    }

    private void loadExistingDesign() {
        Path saved = textureDirectory().resolve(textureName() + ".png");
        // Read an older slot-based drawing as a one-time starting point, but all new
        // saves for large flags go to their own position-specific texture.
        if (!Files.isRegularFile(saved) && !banner) {
            saved = textureDirectory().resolve("flag_cloth_"
                    + String.format(java.util.Locale.ROOT, "%02d", designId) + ".png");
        }
        if (!Files.isRegularFile(saved)) return;
        try {
            BufferedImage image = ImageIO.read(saved.toFile());
            if (image == null) return;
            // Saved textures are 16 vertically stacked animation frames; read only frame zero.
            boolean animatedSheet = image.getHeight() >= image.getWidth() * 2
                    && image.getHeight() % CLOTH_FRAME_COUNT == 0;
            int sourceFrameHeight = animatedSheet
                    ? image.getHeight() / CLOTH_FRAME_COUNT : image.getHeight();
            sourceFrameHeight = Math.min(sourceFrameHeight, image.getHeight());
            BufferedImage scaled = new BufferedImage(canvasWidth, canvasHeight, BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = scaled.createGraphics();
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(image, 0, 0, canvasWidth, canvasHeight,
                    0, 0, image.getWidth(), sourceFrameHeight, null);
            graphics.dispose();
            for (int y = 0; y < canvasHeight; y++)
                for (int x = 0; x < canvasWidth; x++) pixels[y][x] = scaled.getRGB(x, y);
        } catch (IOException ignored) { }
    }

    private void saveDesign() {
        try {
            Path libraryDirectory = savedDesignDirectory();
            Files.createDirectories(libraryDirectory);
            String requestedName = designNameField == null ? "" : designNameField.getText().trim();
            String safeName = requestedName.replaceAll("[^\\p{L}\\p{N}_-]+", "_")
                    .replaceAll("^\\.+|\\.+$", "");
            if (safeName.isBlank()) {
                safeName = "도안_" + java.time.LocalDateTime.now()
                        .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
            }
            if (safeName.length() > 48) safeName = safeName.substring(0, 48);

            final String savedDesignName = safeName;
            BufferedImage canvasCloth = buildStaticCloth();
            BufferedImage staticCloth = scalePixelArt(canvasCloth, 480, 480);
            ImageIO.write(staticCloth, "PNG", libraryDirectory.resolve(safeName + ".png").toFile());

            Path packRoot = FabricLoader.getInstance().getGameDir()
                    .resolve("resourcepacks/UltrasMod_Custom_Art");
            Path textureDir = packRoot.resolve("assets/ultrasmod/textures/block");
            Files.createDirectories(textureDir);
            Files.writeString(packRoot.resolve("pack.mcmeta"), """
                    {
                      "pack": {
                        "pack_format": 46,
                        "description": "Ultras Mod - Custom supporter flags"
                      }
                    }
                    """);

            // The in-game renderer reads the static texture directly. Keep the animated
            // sheet too for compatible banner models, but always update the exact slot
            // used by this placed flag.
            String textureBase = textureName();
            ImageIO.write(buildFlutterSheet(), "PNG",
                    textureDir.resolve(textureBase + ".png").toFile());
            ImageIO.write(staticCloth, "PNG",
                    textureDir.resolve(textureBase + "_static.png").toFile());

            String frameList = java.util.stream.IntStream.range(0, CLOTH_FRAME_COUNT)
                    .mapToObj(Integer::toString)
                    .collect(java.util.stream.Collectors.joining(", "));
            Files.writeString(textureDir.resolve(textureBase + ".png.mcmeta"), """
                    {
                      "animation": {
                        "width": %d,
                        "height": %d,
                        "frametime": 2,
                        "interpolate": true,
                        "frames": [%s]
                      }
                    }
                    """.formatted(canvasWidth, canvasHeight, frameList));

            // Automatically enable the generated pack and reload it. Previously the
            // PNG was only written to disk, so F3+T could not see it until the user
            // manually enabled that pack; this also avoids the wrong design slot.
            var packManager = client.getResourcePackManager();
            packManager.scanPacks();
            String packId = "file/UltrasMod_Custom_Art";
            if (!packManager.hasProfile(packId)) {
                throw new IOException("사용자 도안 리소스팩을 찾지 못했습니다: " + packId);
            }

            // Put the custom artwork first in the selected stack so it has the
            // highest priority over the mod's bundled default flag textures.
            client.options.resourcePacks.remove(packId);
            client.options.resourcePacks.add(0, packId);
            client.options.refreshResourcePacks(packManager);
            client.options.write();

            statusMessage = "도안 저장 완료 · 리소스 다시 불러오는 중...";
            client.reloadResources().whenComplete((ignored, failure) -> client.execute(() -> {
                if (failure != null) {
                    statusMessage = "도안은 저장됐지만 리소스 적용 실패: " + failure.getMessage();
                    if (client.player != null) client.player.sendMessage(Text.literal(statusMessage), false);
                    return;
                }
                if (client.player != null) {
                    client.player.sendMessage(Text.literal(
                            "도안 저장 및 적용 완료: " + savedDesignName + " · 깃발 " + (designId + 1) + "번"
                    ), false);
                }
                close();
            }));
        } catch (IOException | RuntimeException exception) {
            statusMessage = "도안 저장 실패: " + exception.getMessage();
            if (client.player != null) client.player.sendMessage(Text.literal(statusMessage), false);
        }
    }

    private static BufferedImage scalePixelArt(BufferedImage source, int width, int height) {
        BufferedImage scaled = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = scaled.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        graphics.drawImage(source, 0, 0, width, height, null);
        graphics.dispose();
        return scaled;
    }

    private BufferedImage buildStaticCloth() {
        BufferedImage staticCloth = new BufferedImage(canvasWidth, canvasHeight, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < canvasHeight; y++) {
            for (int x = 0; x < canvasWidth; x++) staticCloth.setRGB(x, y, pixels[y][x]);
        }
        return staticCloth;
    }

    /**
     * Creates a looping cloth-material animation. The flag's pole-side edge and
     * the banner's top edge stay anchored; the free fabric ripples and catches light.
     * The artwork is warped together with the cloth, so letters and symbols move naturally.
     */
    private BufferedImage buildFlutterSheet() {
        BufferedImage sheet = new BufferedImage(
                canvasWidth, canvasHeight * CLOTH_FRAME_COUNT, BufferedImage.TYPE_INT_ARGB);

        for (int frame = 0; frame < CLOTH_FRAME_COUNT; frame++) {
            double time = Math.PI * 2.0 * frame / CLOTH_FRAME_COUNT;

            for (int y = 0; y < canvasHeight; y++) {
                double v = y / (double) Math.max(1, canvasHeight - 1);
                for (int x = 0; x < canvasWidth; x++) {
                    double u = x / (double) Math.max(1, canvasWidth - 1);

                    // A flag is attached along its left edge; a banner hangs from its top edge.
                    double freeEdge = banner ? Math.pow(v, 1.45) : Math.pow(u, 1.45);
                    double phase = banner
                            ? time - v * 1.8 + u * 0.45
                            : time - u * 2.05 + v * 0.18;

                    double shiftX = banner
                            ? freeEdge * 2.6 * Math.sin(phase)
                            : freeEdge * 1.5 * Math.cos(phase);
                    double shiftY = banner
                            ? freeEdge * 1.0 * Math.cos(phase)
                            : freeEdge * 3.1 * Math.sin(phase);

                    int sourceX = (int) Math.max(0,
                            Math.min(canvasWidth - 1, Math.round(x + shiftX)));
                    int sourceY = (int) Math.max(0,
                            Math.min(canvasHeight - 1, Math.round(y + shiftY)));
                    int color = pixels[sourceY][sourceX];

                    int alpha = (color >>> 24) & 0xFF;
                    if (alpha != 0) {
                        // Moving light and dark folds make the cloth read as fabric, not a sliding decal.
                        double fold = Math.cos(phase * 1.25 + (banner ? v : u) * 4.5);
                        double brightness = 0.90 + 0.16 * (0.5 + 0.5 * fold);
                        int red = Math.min(255, (int) Math.round(((color >>> 16) & 0xFF) * brightness));
                        int green = Math.min(255, (int) Math.round(((color >>> 8) & 0xFF) * brightness));
                        int blue = Math.min(255, (int) Math.round((color & 0xFF) * brightness));
                        color = (alpha << 24) | (red << 16) | (green << 8) | blue;
                    }

                    sheet.setRGB(x, frame * canvasHeight + y, color);
                }
            }
        }
        return sheet;
    }
}
