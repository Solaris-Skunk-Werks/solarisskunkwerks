package filehandlers;

import common.Constants;
import java.io.File;
import java.io.IOException;
import java.util.prefs.Preferences;

public class ImagePathResolver {
    private final Preferences sswPrefs;

    public ImagePathResolver() {
        this(Preferences.userRoot().node(Constants.SSWPrefs));
    }

    ImagePathResolver(Preferences sswPrefs) {
        this.sswPrefs = sswPrefs;
    }

    public String resolve(String imagePath, String unitName, String unitModel) {
        String storedPath = imagePath == null ? "" : imagePath.trim();
        if (storedPath.isEmpty()) {
            return "";
        }

        String resolvedPath = canonicalPathIfPresent(storedPath);
        if (!resolvedPath.isEmpty()) {
            return resolvedPath;
        }

        String directory = sswPrefs.get("DefaultImagePath", "");
        if (directory.isEmpty()) return storedPath;
        resolvedPath = canonicalPathIfPresent(new File(directory, storedPath).getPath());
        if (!resolvedPath.isEmpty()) {
            return resolvedPath;
        }

        if (unitName == null || unitName.isBlank()) return storedPath;
        File matchedImage = new UnitImageIndex(new File(directory)).find(unitName, unitModel);
        if (matchedImage != null) {
            return canonicalPathIfPresent(matchedImage.getPath());
        }

        return storedPath;
    }

    public String resolve(String imagePath) {
        return resolve(imagePath, "", "");
    }

    private String canonicalPathIfPresent(String imagePath) {
        if (imagePath == null || imagePath.trim().isEmpty()) {
            return "";
        }

        File imageFile = new File(imagePath);
        if (!imageFile.isFile()) {
            return "";
        }

        try {
            return imageFile.getCanonicalPath();
        } catch (IOException ex) {
            return imageFile.getAbsolutePath();
        }
    }
}
