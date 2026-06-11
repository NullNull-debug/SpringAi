package com.jiang.repository;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

@Slf4j
@Component
public class LocalPdfFileRepository implements FileRepository {
    
    @Value("${pdf.storage.path}")
    private Path storagePath;
    
    @Value("classpath:chat-pdf.json")
    private Resource vectorResource;
    
    private final VectorStore vectorStore;
    
    private final Properties chatFiles = new Properties();
    
    public LocalPdfFileRepository(VectorStore vectorStore) {
        this.vectorStore = vectorStore;
    }

    @PostConstruct
    private void init() {
        
        try {
            if (!Files.exists(storagePath)) {
                Files.createDirectories(storagePath);
                log.info("Created PDF storage directory: {}", storagePath);
            }
        } catch (IOException e) {
            log.error("Failed to create storage directory", e);
        }
        
        try {
            File chatPdfFile = new File("chat-pdf.properties");
            
            if (chatPdfFile.exists()) {
                chatFiles.load(new BufferedReader(
                        new InputStreamReader(
                                new FileInputStream(chatPdfFile), 
                                "UTF-8"
                        )
                ));
                log.info("Loaded {} chat-pdf mappings from properties file", chatFiles.size());
            } else {
                log.info("No existing chat-pdf.properties file found, starting fresh");
            }
        } catch (IOException e) {
            log.error("Failed to load chat-pdf.properties", e);
        }
        
        try {
            if (vectorResource.exists()) {
                SimpleVectorStore simpleVectorStore = (SimpleVectorStore) vectorStore;
                simpleVectorStore.load(vectorResource);
                log.info("Loaded vector store data from chat-pdf.json");
            } else {
                log.info("No existing chat-pdf.json file found, starting fresh");
            }
        } catch (Exception e) {
            log.error("Failed to load vector store data", e);
        }
    }

    @PreDestroy
    private void persistent() {
        
        try {
            File chatPdfFile = new File("chat-pdf.properties");
            chatFiles.store(new FileWriter(chatPdfFile, false), "Chat-PDF Mappings");
            log.info("Saved {} chat-pdf mappings to properties file", chatFiles.size());
        } catch (IOException e) {
            log.error("Failed to save chat-pdf.properties", e);
        }
        
        try {
            SimpleVectorStore simpleVectorStore = (SimpleVectorStore) vectorStore;
            File vectorFile = new File("chat-pdf.json");
            simpleVectorStore.save(vectorFile);
            log.info("Saved vector store data to chat-pdf.json");
        } catch (Exception e) {
            log.error("Failed to save vector store data", e);
        }
    }
    
    @Override
    public boolean save(String chatId, Resource resource) {
        
        String filename = resource.getFilename();
        
        if (filename == null || filename.isEmpty()) {
            log.error("Invalid filename for chatId: {}", chatId);
            return false;
        }
        
        String uniqueFilename = chatId + "_" + filename;
        
        File target = new File(storagePath.toFile(), uniqueFilename);
        
        try (InputStream is = resource.getInputStream()) {
            Files.copy(is, target.toPath());
            
            log.info("Saved PDF file: {} -> {}", filename, target.getAbsolutePath());
            
        } catch (IOException e) {
            log.error("Failed to save PDF file: {}", filename, e);
            return false;
        }
        
        chatFiles.put(chatId, uniqueFilename);
        
        return true;
    }

    @Override
    public Resource getFile(String chatId) {
        
        String filename = chatFiles.getProperty(chatId);
        
        if (filename == null) {
            log.warn("No file found for chatId: {}", chatId);
            return null;
        }
        
        File file = new File(storagePath.toFile(), filename);
        
        if (!file.exists()) {
            log.warn("File does not exist: {}", file.getAbsolutePath());
            return null;
        }
        
        return new FileSystemResource(file);
    }
}
