package dev.mutwakil.androidide.iconsrepo.data.importer;

import dev.mutwakil.androidide.plugins.extensions.IProject;
import java.io.File;
import java.util.List;

public interface ImportPathResolver {
    
    File getDrawableDirectory(IProject project);

    List<File> getDrawableDirectories(IProject project);
}
