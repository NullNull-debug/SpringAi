package com.jiang.repository;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Properties;

@Slf4j
@Component
@RequiredArgsConstructor
public class LocalPdfFileRepository implements FileRepository {

    private final VectorStore vectorStore;

    private static final String STORAGE_DIR = "pdf-storage";
    private static final String CHAT_FILES_PROPERTIES = "chat-pdf.properties";
    private static final String VECTOR_STORE_FILE = "chat-pdf.json";

    private final Properties chatFiles = new Properties();

    @Override
    public boolean save(String chatId, Resource resource) {
        try {
            Path storagePath = Paths.get(STORAGE_DIR);
            if (!Files.exists(storagePath)) {
                Files.createDirectories(storagePath);
                log.info("Created storage directory: {}", storagePath.toAbsolutePath());
            }

            String filename = resource.getFilename();
            if (filename == null) {
                log.error("Filename is null");
                return false;
            }
            
            String uniqueFilename = chatId + "_" + filename;
            File target = new File(storagePath.toFile(), uniqueFilename);
            
            try (InputStream is = resource.getInputStream()) {
                Files.copy(is, target.toPath());
            }
            
            log.info("Saved PDF file: {} -> {}", filename, target.getAbsolutePath());
            
            chatFiles.put(chatId, uniqueFilename);
            return true;
        } catch (IOException e) {
            log.error("Failed to save PDF resource.", e);
            return false;
        }
    }

    @Override
    public Resource getFile(String chatId) {
        String filename = chatFiles.getProperty(chatId);
        if (filename == null) {
            log.warn("No file found for chatId: {}", chatId);
            return null;
        }
        File file = new File(STORAGE_DIR, filename);
        log.info("Getting file for chatId {}: {}", chatId, file.getAbsolutePath());
        return new FileSystemResource(file);
    }

    @PostConstruct
    private void init() {
        FileSystemResource pdfResource = new FileSystemResource("chat-pdf.properties");
        if (pdfResource.exists()) {
            try {
                chatFiles.load(new BufferedReader(new InputStreamReader(pdfResource.getInputStream(), StandardCharsets.UTF_8)));
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }
        FileSystemResource vectorResource = new FileSystemResource("chat-pdf.json");
        if (vectorResource.exists()) {
            SimpleVectorStore simpleVectorStore = (SimpleVectorStore) vectorStore;
            simpleVectorStore.load(vectorResource);
        }
    }

    @PreDestroy
    private void persistent() {
        try {
            chatFiles.store(new FileWriter("chat-pdf.properties"), LocalDateTime.now().toString());
            SimpleVectorStore simpleVectorStore = (SimpleVectorStore) vectorStore;
            simpleVectorStore.save(new File("chat-pdf.json"));
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
}