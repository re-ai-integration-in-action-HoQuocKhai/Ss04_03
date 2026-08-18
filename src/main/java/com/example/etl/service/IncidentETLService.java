package com.example.etl.service;

import com.example.etl.dto.IncidentExtraction;
import com.example.etl.entity.IncidentReport;
import com.example.etl.repository.IncidentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IncidentETLService {
    
    private static final Logger log = LoggerFactory.getLogger(IncidentETLService.class);
    
    private final ChatModel chatModel;
    private final IncidentRepository repository;

    public IncidentETLService(ChatModel chatModel, IncidentRepository repository) {
        this.chatModel = chatModel;
        this.repository = repository;
    }

    @Transactional(rollbackFor = Exception.class)
    public IncidentReport processReport(String rawMessage) {
        log.info("Bắt đầu xử lý tin nhắn sự cố: '{}'", rawMessage);
        
        try {
            BeanOutputConverter<IncidentExtraction> converter = new BeanOutputConverter<>(IncidentExtraction.class);
            String formatInstructions = converter.getFormatInstructions();
            Prompt prompt = new Prompt("Phân tích tin nhắn sự cố sau: " + rawMessage + "\n" + formatInstructions);
            
            // 1. Gọi LLM
            String rawResponse = chatModel.call(prompt).getResult().getOutput().getContent();
            log.debug("Phản hồi thô từ AI: {}", rawResponse);
            
            // 2. Làm sạch Markdown bọc JSON (Chống lỗi Parse)
            String cleanJson = cleanMarkdown(rawResponse);
            
            // 3. Parse JSON thành DTO
            IncidentExtraction dto = converter.convert(cleanJson);
            if (dto == null) {
                throw new IllegalStateException("Kết quả parse DTO bị null.");
            }
            log.info("AI đã bóc tách thành công JSON DTO: {}", dto);
            
            // 4. Kiểm chứng dữ liệu phòng thủ (Defensive Validation)
            validateDto(dto);
            
            // 5. Mapping sang Entity và lưu DB
            IncidentReport entity = new IncidentReport();
            entity.setOrderCode(dto.orderCode());
            entity.setLicensePlate(dto.licensePlate());
            entity.setIncidentType(dto.incidentType());
            entity.setUrgency(dto.urgency());
            
            IncidentReport saved = repository.save(entity);
            log.info("Lưu Database thành công, ID: {}", saved.getId());
            return saved;
            
        } catch (Exception e) {
            log.error("Xảy ra lỗi trong luồng ETL. Transaction sẽ bị Rollback. Nguyên nhân: {}", e.getMessage(), e);
            throw new RuntimeException("ETL Process failed", e);
        }
    }

    /**
     * Helper method để cắt bỏ các thẻ markdown (VD: ```json ... ```) thừa do LLM sinh ra
     */
    private String cleanMarkdown(String text) {
        if (text == null) return "";
        // Biểu thức regex loại bỏ thẻ bao bọc code block markdown
        return text.replaceAll("(?s)^```(?:json)?\\s*(.*?)\\s*```$", "$1").trim();
    }

    /**
     * Defensive Validation: Kiểm tra chặt chẽ DTO trước khi ánh xạ sang Entity
     */
    private void validateDto(IncidentExtraction dto) {
        // Kiểm tra Order Code
        if (dto.orderCode() == null || dto.orderCode().trim().isEmpty()) {
            throw new IllegalArgumentException("Dữ liệu bóc tách thiếu mã đơn hàng (orderCode).");
        }
        
        // Kiểm tra License Plate (Định dạng cơ bản: 29A-12345 hoặc 29A-123.45)
        if (dto.licensePlate() == null || !dto.licensePlate().matches("^[0-9]{2}[A-Z]-[0-9]{4,5}$") && !dto.licensePlate().matches("^[0-9]{2}[A-Z]-[0-9]{3}\\.[0-9]{2}$")) {
            throw new IllegalArgumentException("Biển số xe không hợp lệ (yêu cầu định dạng chuẩn VN).");
        }
        
        // Kiểm tra Urgency (Enum giả lập)
        if (dto.urgency() == null || !isValidUrgency(dto.urgency())) {
            throw new IllegalArgumentException("Mức độ khẩn cấp (urgency) phải là: LOW, MEDIUM, HIGH hoặc CRITICAL.");
        }
    }

    private boolean isValidUrgency(String urgency) {
        return urgency.equals("LOW") || urgency.equals("MEDIUM") || urgency.equals("HIGH") || urgency.equals("CRITICAL");
    }
}
