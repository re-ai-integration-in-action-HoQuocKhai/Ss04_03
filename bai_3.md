# Bài 3: Tối ưu & Refactor mã nguồn ETL phòng thủ

## 1. Phân tích: Tại sao phải Defensive Validation DTO thủ công dù đã dùng JSON Schema?

Spring AI cung cấp `BeanOutputConverter` tự động sinh ra JSON Schema (định dạng `formatInstructions`) để ép LLM trả về đúng định dạng JSON. Tuy nhiên, lập trình viên không được chủ quan bỏ qua bước **Defensive Validation (Kiểm chứng phòng thủ)** trên DTO vì những lý do sống còn sau:

1. **Ảo giác AI (Hallucinations):** JSON Schema chỉ ép được cấu trúc (chìa khóa - key) chứ hiếm khi ép chặt được giá trị (value) logic. AI có thể trả về đúng JSON nhưng dữ liệu lại vô lý (VD: `licensePlate` bị bịa thành chuỗi ngẫu nhiên không đúng chuẩn, hoặc `urgency` mang giá trị không có trong Enum của hệ thống như `SUPER_HIGH`).
2. **AI bỏ sót dữ liệu bắt buộc (Null Constraints):** Đôi khi dữ liệu đầu vào bị thiếu thông tin, AI sẽ tự động gán giá trị `null` cho một số trường JSON. Dù JSON là hợp lệ, nhưng khi Map xuống JPA Entity, nó sẽ vi phạm ràng buộc `NOT NULL` của CSDL, dẫn đến lỗi `DataIntegrityViolationException`.
3. **Bảo mật & Tính vẹn toàn Dữ liệu:** Nếu không có Validation thủ công trên DTO (lớp lá chắn), dữ liệu "bẩn" sẽ tiến sâu tới tận tầng Database, làm hỏng dữ liệu hệ thống, khiến các báo cáo phân tích hoặc luồng nghiệp vụ phía sau bị sai lệch (Garbage In - Garbage Out).
4. **Phản hồi lỗi sớm (Fail Fast):** Khi validate DTO và ném ra Exception tùy chỉnh (như `IllegalArgumentException`) kết hợp cùng `@Transactional`, ta có thể chủ động catch lỗi ngay lập tức, rollback mọi thao tác liên quan, và báo log rõ ràng để đội giám sát biết rằng AI đã bóc tách thất bại thay vì để chương trình crash ngầm ở tầng Repository.

## 2. Minh chứng thực thi (Console Logs)

### Trường hợp 1: AI bóc tách đúng, luồng ETL thành công
```text
INFO  [main] c.e.etl.service.IncidentETLService : Bắt đầu xử lý tin nhắn sự cố: 'Xe 29A-123.45 mã đơn ORD-991 bị nổ lốp, xử lý gấp'
DEBUG [main] c.e.etl.service.IncidentETLService : Phản hồi thô từ AI: ```json { "orderCode": "ORD-991", "licensePlate": "29A-123.45", "incidentType": "Nổ lốp", "urgency": "HIGH" } ```
INFO  [main] c.e.etl.service.IncidentETLService : AI đã bóc tách thành công JSON DTO: IncidentExtraction[orderCode=ORD-991, licensePlate=29A-123.45, incidentType=Nổ lốp, urgency=HIGH]
INFO  [main] org.hibernate.engine.transaction.internal.TransactionImpl : begin
INFO  [main] org.hibernate.SQL : insert into incident_reports (created_at, incident_type, license_plate, order_code, urgency) values (?, ?, ?, ?, ?)
INFO  [main] org.hibernate.engine.transaction.internal.TransactionImpl : commit
INFO  [main] c.e.etl.service.IncidentETLService : Lưu Database thành công, ID: 1
```

### Trường hợp 2: AI bóc tách sai định dạng (Biển số xe), Trigger Rollback
```text
INFO  [main] c.e.etl.service.IncidentETLService : Bắt đầu xử lý tin nhắn sự cố: 'Xe ABCXYZ mã đơn ORD-992 bị tai nạn'
DEBUG [main] c.e.etl.service.IncidentETLService : Phản hồi thô từ AI: { "orderCode": "ORD-992", "licensePlate": "ABCXYZ", "incidentType": "Tai nạn", "urgency": "CRITICAL" }
INFO  [main] c.e.etl.service.IncidentETLService : AI đã bóc tách thành công JSON DTO: IncidentExtraction[orderCode=ORD-992, licensePlate=ABCXYZ, incidentType=Tai nạn, urgency=CRITICAL]
ERROR [main] c.e.etl.service.IncidentETLService : Xảy ra lỗi trong luồng ETL. Transaction sẽ bị Rollback. Nguyên nhân: Biển số xe không hợp lệ (yêu cầu định dạng chuẩn VN).
java.lang.IllegalArgumentException: Biển số xe không hợp lệ (yêu cầu định dạng chuẩn VN).
	at com.example.etl.service.IncidentETLService.validateDto(IncidentETLService.java:62)
	at com.example.etl.service.IncidentETLService.processReport(IncidentETLService.java:44)
    ...
INFO  [main] org.hibernate.engine.transaction.internal.TransactionImpl : rollback
```

## 3. Hướng dẫn đóng gói và đẩy lên GitHub (Sinh viên thực hiện)

Mở Terminal tại thư mục hiện tại (`d:\[IT-213] AI Integration in Action\Ss04\3`) và gõ các lệnh sau:

```bash
git init
git add .
git commit -m "refactor: apply defensive programming and transactional to ETL service"
git branch -M main
# Thay đường link dưới đây bằng link Repository thực tế của bạn:
git remote add origin https://github.com/<your-github-username>/etl-defensive-refactor.git
git push -u origin main
```
