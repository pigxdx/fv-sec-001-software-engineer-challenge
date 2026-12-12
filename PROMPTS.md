# Prompts

## Prompt 1

đọc kĩ đề bài trong README giúp tôi, phân tích yêu cầu cho rõ rồi liệt kê ra những chỗ dễ sai ấy. kiểu schema CSV gồm những cột gì, cách tính CTR với CPA, làm tròn với tie-break khi bằng điểm thì sao, dòng hỏng/dòng thiếu dữ liệu xử lý thế nào, mã thoát của CLI nữa. file dữ liệu cũng gần 1GB nên nhớ để ý luôn vụ hiệu năng nhé.

## Prompt 2

tôi muốn làm bằng java, mà file dữ liệu tới ~1GB nên phải xử lý nhanh với ít tốn bộ nhớ nhé. java 25 thì sao, cài qua sdkman luôn được không.

cứ làm theo kiểu A+B đi: một engine nhanh để chạy dữ liệu thật, với thêm một engine đơn giản làm bản đối chứng để kiểm tra kết quả cho chắc. không dùng thư viện runtime ngoài đâu, chỉ dùng thư viện chuẩn của Java thôi.

## Prompt 3

ok chốt vậy đi, giờ code giúp tôi từng phần theo đúng thiết kế đã chốt. cứ code trước đi, chạy sau cũng được.

viết test trước cho các trường hợp biên rồi mới code, nhớ thêm test golden với differential test so kết quả hai engine ở nhiều số luồng với nhiều kích thước chunk khác nhau. để ý mấy chỗ như BOM đầu file, header bị đảo thứ tự cột, dòng cuối không có newline, spend là số thập phân thì đừng dùng double mà tính sai tiền.

## Prompt 4

code xong thì chạy thử trên file ad_data.csv thật (~1GB) giúp tôi xem nó có chạy được không, kết quả fast với simple có trùng nhau không.

rồi viết thêm script benchmark đo thời gian với bộ nhớ, làm luôn Dockerfile với README, trong README nhớ ghi cách chạy, thời gian chạy file 1GB với peak memory đo được.

## Prompt 5

nhìn lại mấy số benchmark vừa đo được trên máy của tôi xem có ổn chưa. phân tích thử điểm nghẽn đang nằm ở đâu, do JIT warmup, do chia luồng chưa đều hay do phải quét lại dữ liệu, còn chỗ nào tối ưu thêm được không.

## Prompt 6

review code với specs xem đã code chuẩn chưa, chỗ nào trùng lặp hoặc xử lý biên còn chưa gọn thì sửa lại giúp tôi.

tiện thể tối ưu luôn đường xử lý chính, kiểu parse một lần theo byte với tra cứu bảng băm theo khóa ngắn trên L1 cache ấy. sửa xong nhớ chạy lại toàn bộ test với benchmark, build Docker kiểm tra lại cho chắc rồi mới thôi nhé.
