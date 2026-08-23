package crou.pva.ss08_hw02_phamvietan_ptithn144;

import crou.pva.ss08_hw02_phamvietan_ptithn144.service.ChunkingService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.ai.document.Document;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class ChunkingServiceTest {

    private static final Logger log = LoggerFactory.getLogger(ChunkingServiceTest.class);

    @Autowired
    private ChunkingService chunkingService;

    @Test
    @DisplayName("Kiem thu dang ky Beans va thuc thi Chunking cho Tai lieu Loai A va Loai B")
    void testChunkingStrategies() throws Exception {
        log.info("================================================================================");
        log.info("KIEM THU 1: CHUNKING CHO TAI LIEU LOAI A (QUY TRINH HOAN TIEN - TUNG BUOC)");
        log.info("================================================================================");

        ClassPathResource resA = new ClassPathResource("documents/loai-a-quy-trinh-hoan-tien.md");
        try (InputStream is = resA.getInputStream()) {
            String contentA = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            Map<String, Object> metaA = new HashMap<>();
            metaA.put("doc_type", "Loai_A_QuyTrinhHoanTien");
            metaA.put("source", "loai-a-quy-trinh-hoan-tien.md");

            List<Document> chunksA = chunkingService.chunkDocumentTypeA(contentA, metaA);
            assertNotNull(chunksA);
            assertFalse(chunksA.isEmpty());

            for (int i = 0; i < chunksA.size(); i++) {
                Document c = chunksA.get(i);
                log.info("Chunk Loai A [{}/{}]: do dai = {} ky tu | Noi dung:\n{}", 
                        i + 1, chunksA.size(), c.getContent().length(), c.getContent());
            }
        }

        log.info("================================================================================");
        log.info("KIEM THU 2: CHUNKING CHO TAI LIEU LOAI B (QUY CHE LOYALTY - PHAN CAP DE MUC)");
        log.info("================================================================================");

        ClassPathResource resB = new ClassPathResource("documents/loai-b-quy-che-khach-hang-than-thiet.md");
        try (InputStream is = resB.getInputStream()) {
            String contentB = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            Map<String, Object> metaB = new HashMap<>();
            metaB.put("doc_type", "Loai_B_QuyCheLoyalty");
            metaB.put("source", "loai-b-quy-che-khach-hang-than-thiet.md");

            List<Document> chunksB = chunkingService.chunkDocumentTypeB(contentB, metaB);
            assertNotNull(chunksB);
            assertTrue(chunksB.size() >= 4, "Tai lieu Loai B phai duoc tach thanh it nhat 4 de muc");

            for (int i = 0; i < chunksB.size(); i++) {
                Document c = chunksB.get(i);
                log.info("Chunk Loai B [{}/{}]: Section = '{}' | Level = {} | Noi dung:\n{}", 
                        i + 1, chunksB.size(), c.getMetadata().get("section_title"), 
                        c.getMetadata().get("header_level"), c.getContent());
            }
        }

        log.info("Ket qua: Ca 2 Bean TextSplitter deu duoc dang ky thanh cong vao Spring Context va hoat dong chuan xac!");
    }
}
