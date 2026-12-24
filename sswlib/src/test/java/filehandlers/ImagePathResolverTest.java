package filehandlers;

import common.Constants;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.file.Files;
import java.util.prefs.Preferences;

import static org.junit.Assert.assertEquals;

public class ImagePathResolverTest {
    private Preferences prefs;
    private String previousDefaultImagePath;

    @Before
    public void setUp() {
        prefs = Preferences.userRoot().node(Constants.SSWPrefs);
        previousDefaultImagePath = prefs.get("DefaultImagePath", null);
    }

    @After
    public void tearDown() {
        if (previousDefaultImagePath == null) {
            prefs.remove("DefaultImagePath");
        } else {
            prefs.put("DefaultImagePath", previousDefaultImagePath);
        }
    }

    @Test
    public void keepsBlankImagePathBlank() {
        ImagePathResolver resolver = new ImagePathResolver();

        assertEquals("", resolver.resolve(""));
    }

    @Test
    public void resolvesExistingAbsoluteImagePath() throws Exception {
        File image = Files.createTempFile("balgaire", ".png").toFile();
        ImagePathResolver resolver = new ImagePathResolver();

        assertEquals(image.getCanonicalPath(), resolver.resolve(image.getAbsolutePath()));
    }

    @Test
    public void resolvesRelativePathFromDefaultImageDirectory() throws Exception {
        File directory = Files.createTempDirectory("ssw-images").toFile();
        File image = new File(directory, "Balgaire.png");
        Files.write(image.toPath(), new byte[] {1});
        prefs.put("DefaultImagePath", directory.getAbsolutePath());
        ImagePathResolver resolver = new ImagePathResolver();

        assertEquals(image.getCanonicalPath(), resolver.resolve("Balgaire.png"));
    }

    @Test
    public void resolvesMatchingImageFromDefaultImageDirectory() throws Exception {
        File directory = Files.createTempDirectory("ssw-images").toFile();
        File image = new File(directory, "balgaire_line_art.png");
        Files.write(image.toPath(), new byte[] {1});
        prefs.put("DefaultImagePath", directory.getAbsolutePath());
        ImagePathResolver resolver = new ImagePathResolver();

        assertEquals(image.getCanonicalPath(), resolver.resolve("missing.png", "Balgaire", "BGR-2"));
    }

    @Test
    public void preservesStoredPathWhenNoResolutionExists() {
        ImagePathResolver resolver = new ImagePathResolver();

        assertEquals("missing.png", resolver.resolve("missing.png", "Balgaire", "BGR-2"));
    }

    @Rule
    public TemporaryFolder images = new TemporaryFolder();

    private ImagePathResolver configuredResolver() {
        prefs.put("DefaultImagePath", images.getRoot().getAbsolutePath());
        return new ImagePathResolver(prefs);
    }

    @Test
    public void stalkerDoesNotMatchNightStalker() throws Exception {
        images.newFile("Night Stalker.png");
        assertEquals("missing.png", configuredResolver().resolve("missing.png", "Stalker", "STK-3F"));
    }

    @Test
    public void shadowHawkDoesNotMatchIicOrAnotherVariant() throws Exception {
        images.newFile("Shadow Hawk IIC.jpg");
        images.newFile("ShadowHawkIIC_PP.jpg");
        images.newFile("Shadow Hawk SHD-5M2.png");
        images.newFile("Shadow Hawk SHD-2H.png");
        assertEquals("missing.png", configuredResolver().resolve("missing.png", "Shadow Hawk", "SHD-5M"));
    }

    @Test
    public void exactVariantOutranksChassisAndOtherDesigns() throws Exception {
        images.newFile("Shadow Hawk.png");
        images.newFile("Shadow Hawk IIC.png");
        images.newFolder("variants");
        File variant = images.newFile("variants/shd_5m-ShadowHawk.PNG");
        assertEquals(variant.getCanonicalPath(),
                configuredResolver().resolve("missing.png", "Shadow Hawk", "SHD-5M"));
    }

    @Test
    public void knownArtSuffixDoesNotMakeAnUnrelatedChassisEligible() throws Exception {
        images.newFile("Shadow Hawk IIC_PP.jpg");
        File chassis = images.newFile("ShadowHawk_PP.jpg");
        assertEquals(chassis.getCanonicalPath(),
                configuredResolver().resolve("missing.png", "Shadow Hawk", "SHD-5M"));
        assertEquals(chassis.getCanonicalPath(),
                new Media().FindMatchingImage("Shadow Hawk", "SHD-5M", images.getRoot().getPath()));
    }

    @Test
    public void onlyExplicitImagePathsCanOverrideTheTitle() throws Exception {
        File custom = images.newFile("Night Stalker.png");
        images.newFile("Stalker STK-3F.png");
        assertEquals(custom.getCanonicalPath(), configuredResolver().resolve(custom.getName(), "Stalker", "STK-3F"));
    }

    @Test
    public void missingTitleDoesNotPickArbitraryFiles() throws Exception {
        images.newFile("Archer.png");
        assertEquals("missing.png", configuredResolver().resolve("missing.png", "---", ""));
    }

    @Test
    public void mediaUsesTheRequestedFolderAndIgnoresNonImages() throws Exception {
        File first = images.newFolder("first");
        File second = images.newFolder("second");
        File firstImage = images.newFile("first/Stalker.png");
        File secondImage = images.newFile("second/Stalker.png");
        images.newFile("second/Stalker STK-3F.ssw");
        Media media = new Media();
        assertEquals(firstImage.getCanonicalPath(), media.FindMatchingImage("Stalker", "STK-3F", first.getPath()));
        assertEquals(secondImage.getCanonicalPath(), media.FindMatchingImage("Stalker", "STK-3F", second.getPath()));
    }

    @Test
    public void preservesDistinctChassisCodesAndIicModels() throws Exception {
        File original = images.newFile("SHD-Shadowhawk.png");
        File clan = images.newFile("Shadow Hawk IIC 7.png");
        images.newFile("Other-Shadowhawk.png");
        ImagePathResolver resolver = configuredResolver();
        assertEquals(original.getCanonicalPath(), resolver.resolve("missing.png", "Shadow Hawk", "SHD-5M"));
        assertEquals(clan.getCanonicalPath(), resolver.resolve("missing.png", "Shadow Hawk IIC", "7"));
        assertEquals("missing.png", resolver.resolve("missing.png", "Shadow Hawk", "XYZ-5M"));
    }

    @Test
    public void modelCodesAreSpecificButBareConfigurationLettersAreNot() throws Exception {
        File model = images.newFile("STK-3F.png");
        images.newFile("A.png");
        ImagePathResolver resolver = configuredResolver();
        assertEquals(model.getCanonicalPath(), resolver.resolve("missing.png", "Stalker", "STK-3F"));
        assertEquals("missing.png", resolver.resolve("missing.png", "Timber Wolf", "A"));
    }

    @Test
    public void exactAlternateNameAndVariantBeatGeneralArt() throws Exception {
        images.newFile("Timber Wolf RGilClan v05.png");
        File variant = images.newFile("Mad Cat Prime FSW.jpg");
        assertEquals(variant.getCanonicalPath(),
                configuredResolver().resolve("missing.png", "Timber Wolf (Mad Cat)", "Prime"));
    }

    @Test
    public void prefersPlainTitleAndBreaksEquivalentTiesByPath() throws Exception {
        images.newFile("Stalker_PP.png");
        images.newFolder("z");
        images.newFile("z/Stalker.png");
        images.newFolder("a");
        File first = images.newFile("a/STALKER.jpg");
        assertEquals(first.getCanonicalPath(), configuredResolver().resolve("missing.png", "Stalker", "STK-3F"));
    }

    @Test
    public void emptyDirectoryDoesNotStayCached() throws Exception {
        Media media = new Media();
        String path = images.getRoot().getPath();
        assertEquals("", media.FindMatchingImage("Stalker", "STK-3F", path));
        File image = images.newFile("Stalker RGilClan v24.png");
        assertEquals(image.getCanonicalPath(), media.FindMatchingImage("Stalker", "STK-3F", path));
    }
}
