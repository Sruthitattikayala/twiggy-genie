package com.twiggy.genie.importer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Runs the idempotent official dataset importer at startup when enabled.
 * Safely skips with a warning if the configured directory is missing on another machine.
 */
@Component
public class DatasetImportRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DatasetImportRunner.class);

    private final DatasetImporter datasetImporter;
    private final String datasetDir;
    private final boolean importOnStartup;

    public DatasetImportRunner(
            DatasetImporter datasetImporter,
            @Value("${app.dataset.dir:}") String datasetDir,
            @Value("${app.dataset.import-on-startup:true}") boolean importOnStartup
    ) {
        this.datasetImporter = datasetImporter;
        this.datasetDir = datasetDir;
        this.importOnStartup = importOnStartup;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!importOnStartup) {
            log.info("Dataset import on startup is disabled (app.dataset.import-on-startup=false).");
            return;
        }
        if (datasetDir == null || datasetDir.isBlank()) {
            log.warn("app.dataset.dir is not configured; skipping official dataset import.");
            return;
        }
        Path path = Path.of(datasetDir);
        if (!Files.isDirectory(path)) {
            log.warn("Official dataset directory not found at {}; skipping import.", path);
            return;
        }
        datasetImporter.importFromDirectory(path);
    }
}
