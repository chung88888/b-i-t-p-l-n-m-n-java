package com.gymmanagement.reporting;

import static org.assertj.core.api.Assertions.assertThat;

import com.gymmanagement.reporting.ReportDtos.GroupBy;
import com.gymmanagement.reporting.ReportDtos.Range;
import com.gymmanagement.reporting.ReportDtos.Revenue;
import com.gymmanagement.reporting.ReportDtos.RevenuePoint;
import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.util.List;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

class RevenueWorkbookTest {

    @Test
    void monthlyBucketsIncludeBothBoundaryMonths() {
        var range = new Range(LocalDate.parse("2026-01-31"), LocalDate.parse("2026-03-01"));
        assertThat(GroupBy.MONTH.keys(range)).containsExactly("2026-01", "2026-02", "2026-03");
    }

    @Test
    void workbookCanBeReadAndKeepsLargeAmountsExact() throws Exception {
        var day = LocalDate.parse("2026-12-12");
        String large = "999999999999999991";
        var report = new Revenue(day, day, GroupBy.DAY, large, List.of(),
                List.of(new RevenuePoint(day.toString(), large, large, "2", "0", "0")));
        byte[] bytes = new RevenueWorkbook().write(report);
        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            var sheet = workbook.getSheet("Doanh thu");
            assertThat(sheet.getRow(0).getCell(0).getStringCellValue()).isEqualTo("Kỳ");
            assertThat(sheet.getRow(1).getCell(1).getCellType()).isEqualTo(CellType.STRING);
            assertThat(sheet.getRow(1).getCell(1).getStringCellValue()).isEqualTo(large);
            assertThat(sheet.getRow(1).getCell(2).getNumericCellValue()).isEqualTo(2);
        }
    }
}
