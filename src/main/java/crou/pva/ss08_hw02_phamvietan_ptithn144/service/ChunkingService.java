package crou.pva.ss08_hw02_phamvietan_ptithn144.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.document.DocumentTransformer;
import org.springframework.ai.transformer.splitter.TextSplitter;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class ChunkingService {

    private static final Logger log = LoggerFactory.getLogger(ChunkingService.class);

    private final TextSplitter tokenSplitterForTypeA;
    private final DocumentTransformer headerSplitterForTypeB;

    public ChunkingService(@Qualifier("tokenSplitterForTypeA") TextSplitter tokenSplitterForTypeA,
                           @Qualifier("headerSplitterForTypeB") DocumentTransformer headerSplitterForTypeB) {
        this.tokenSplitterForTypeA = tokenSplitterForTypeA;
        this.headerSplitterForTypeB = headerSplitterForTypeB;
    }

    public List<Document> chunkDocumentTypeA(String rawText, Map<String, Object> metadata) {
        log.info("Thuc hien Token-based Chunking cho Tai lieu Loai A (Quy trinh tung buoc)...");
        Document doc = new Document(rawText, metadata);
        List<Document> chunks = tokenSplitterForTypeA.apply(List.of(doc));
        log.info("Ket qua: Tao ra {} chunks voi kich thuoc token va minChunkSizeChars duoc kiem soat.", chunks.size());
        return chunks;
    }

    public List<Document> chunkDocumentTypeB(String rawText, Map<String, Object> metadata) {
        log.info("Thuc hien Header-based Chunking cho Tai lieu Loai B (Quy che phan cap Chuong/Dieu)...");
        Document doc = new Document(rawText, metadata);
        List<Document> chunks = headerSplitterForTypeB.apply(List.of(doc));
        log.info("Ket qua: Tao ra {} chunks theo phan cap Header Markdown kem Metadata.", chunks.size());
        return chunks;
    }
}
