package com.gymmanagement.reporting;

import com.gymmanagement.reporting.ReportDtos.Revenue;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

@Component
class RevenueWorkbook {

    byte[] write(Revenue report) throws IOException {
        try (var workbook = new XSSFWorkbook(); var bytes = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("Doanh thu");
            String[] headers = {"Kỳ", "Hội viên", "PT", "Bán lẻ", "Đồ ăn", "Tổng VND"};
            var header = sheet.createRow(0);
            var bold = workbook.createFont();
            bold.setBold(true);
            var heading = workbook.createCellStyle();
            heading.setFont(bold);
            for (int column = 0; column < headers.length; column++) {
                var cell = header.createCell(column);
                cell.setCellValue(headers[column]);
                cell.setCellStyle(heading);
                sheet.setColumnWidth(column, 22 * 256);
            }
            sheet.createFreezePane(1, 1);
            int index = 1;
            for (var point : report.rows()) {
                var row = sheet.createRow(index++);
                row.createCell(0).setCellValue(point.period());
                money(row.createCell(1), point.membershipVnd());
                money(row.createCell(2), point.ptVnd());
                money(row.createCell(3), point.retailVnd());
                money(row.createCell(4), point.foodVnd());
                money(row.createCell(5), point.totalVnd());
            }
            var total = sheet.createRow(index);
            total.createCell(0).setCellValue("Tổng kỳ");
            money(total.createCell(5), report.totalVnd());
            workbook.write(bytes);
            return bytes.toByteArray();
        }
    }

    private static void money(Cell cell, String exactVnd) {
        BigDecimal amount = new BigDecimal(exactVnd);
        if (amount.precision() <= 15) {
            cell.setCellValue(amount.doubleValue());
        } else {
            cell.setCellValue(exactVnd);
        }
    }
}
