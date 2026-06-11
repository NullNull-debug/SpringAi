package com.jiang.controller;

import com.jiang.entity.vo.Result;
import com.jiang.exception.ResourceNotFoundException;
import com.jiang.repository.ChatHistoryRepository;
import com.jiang.repository.FileRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.ExtractedTextFormatter;
import org.springframework.ai.reader.pdf.PagePdfDocumentReader;
import org.springframework.ai.reader.pdf.config.PdfDocumentReaderConfig;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.annotation.Async;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import reactor.core.publisher.Flux;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;

import static org.springframework.ai.chat.client.advisor.AbstractChatMemoryAdvisor.CHAT_MEMORY_CONVERSATION_ID_KEY;

@Slf4j
@RestController
@RequestMapping("/ai/pdf")
public class PdfController {

    private final FileRepository fileRepository;
    private final VectorStore vectorStore;
    private final ChatClient pdfChatClient;
    private final ChatHistoryRepository chatHistoryRepository;
    
    public PdfController(FileRepository fileRepository,
                        VectorStore vectorStore,
                        @Qualifier("PdfChatClient") ChatClient pdfChatClient,
                        ChatHistoryRepository chatHistoryRepository) {
        this.fileRepository = fileRepository;
        this.vectorStore = vectorStore;
        this.pdfChatClient = pdfChatClient;
        this.chatHistoryRepository = chatHistoryRepository;
    }

    @RequestMapping(value="/chat", method = {RequestMethod.GET, RequestMethod.POST}, produces = "text/html;charset=utf-8")
    public Flux<String> chat(@RequestParam("prompt") String prompt, @RequestParam("chatId") String chatId) {
        log.info("Received PDF chat request: chatId={}, prompt={}", chatId, prompt);
        Resource file = fileRepository.getFile(chatId);
        
        if (file == null) {
            log.warn("File not found for chatId: {}", chatId);
            throw new ResourceNotFoundException("会话文件不存在！请先上传PDF文件。");
        }
        
        if (!file.exists()) {
            log.warn("File exists but resource not found: {}", file.getFilename());
            throw new ResourceNotFoundException("会话文件不存在！请重新上传PDF文件。");
        }

        chatHistoryRepository.save("pdf", chatId);
        String filename = file.getFilename();
        log.info("Processing PDF chat with file: {}", filename);

        return pdfChatClient.prompt()
                .user(prompt)
                .advisors(a -> a.param(CHAT_MEMORY_CONVERSATION_ID_KEY, chatId))
                .stream()
                .content();
    }

    @RequestMapping("/upload/{chatId}")
    public Result uploadPdf(@PathVariable String chatId, @RequestParam("file") MultipartFile file) {
        try {
            log.info("Starting PDF upload: chatId={}, filename={}, size={}", 
                    chatId, file.getOriginalFilename(), file.getSize());
            
            if (!Objects.equals(file.getContentType(), "application/pdf")) {
                log.warn("Invalid file type: {}", file.getContentType());
                return Result.fail("只能上传PDF文件！");
            }
            
            boolean success = fileRepository.save(chatId, file.getResource());
            
            if (!success) {
                log.error("Failed to save file for chatId: {}", chatId);
                return Result.fail("保存文件失败！");
            }
            
            writeToVectorStoreAsync(file.getResource());
            
            log.info("File uploaded successfully, vector store indexing in background: {}", file.getOriginalFilename());
            return Result.ok();
            
        } catch (Exception e) {
            log.error("Failed to upload PDF.", e);
            return Result.fail("上传文件失败！");
        }
    }
    
    @Async
    public void writeToVectorStoreAsync(Resource resource) {
        log.info("Starting async vector store write for: {}", resource.getFilename());
        
        try {
            writeToVectorStore(resource);
            log.info("Successfully wrote to vector store: {}", resource.getFilename());
        } catch (Exception e) {
            log.error("Failed to write to vector store asynchronously", e);
        }
    }

    @GetMapping("/file/{chatId}")
    public ResponseEntity<Resource> download(@PathVariable("chatId") String chatId) throws IOException {
        Resource resource = fileRepository.getFile(chatId);
        
        if (!resource.exists()) {
            return ResponseEntity.notFound().build();
        }
        
        String filename = URLEncoder.encode(
                Objects.requireNonNull(resource.getFilename()), 
                StandardCharsets.UTF_8
        );
        
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header("Content-Disposition", "attachment; filename=\"" + filename + "\"")
                .body(resource);
    }

    private void writeToVectorStore(Resource resource) {
        PagePdfDocumentReader reader = new PagePdfDocumentReader(
                resource,
                PdfDocumentReaderConfig.builder()
                        .withPageExtractedTextFormatter(ExtractedTextFormatter.defaults())
                        .withPagesPerDocument(1)
                        .build()
        );
        
        List<Document> documents = reader.read();
        
        vectorStore.add(documents);
    }
}
