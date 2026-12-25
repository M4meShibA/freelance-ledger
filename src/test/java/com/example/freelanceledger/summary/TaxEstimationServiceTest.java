package com.example.freelanceledger.summary;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/** 期待値は、国税庁のタックスアンサー No.1199(基礎控除)と No.2260(所得税の税率)から手で計算した。 */
class TaxEstimationServiceTest {

    private static final long BLUE_RETURN_DEDUCTION = 650_000;

    private final TaxEstimationService service = new TaxEstimationService();

    @ParameterizedTest(name = "{0}年・合計所得{1}円 → 基礎控除{2}円")
    @DisplayName("所得税の基礎控除は、年と合計所得金額の区分で決まる")
    @CsvSource({
            // 令和6年分以前
            "2024,  1320000,  480000", "2024, 23500000,  480000",
            // 令和7年分
            "2025,  1320000,  950000", "2025,  1320001,  880000",
            "2025,  3360000,  880000", "2025,  3360001,  680000",
            "2025,  4890000,  680000", "2025,  4890001,  630000",
            "2025,  6550000,  630000", "2025,  6550001,  580000",
            "2025, 23500000,  580000",
            // 令和8年分・令和9年分
            "2026,  1320000, 1040000", "2026,  4890000, 1040000",
            "2026,  4890001,  670000", "2026,  6550000,  670000",
            "2026,  6550001,  620000", "2026, 23500000,  620000",
            "2027,  4890000, 1040000", "2027,  4890001,  670000",
            "2027,  6550001,  620000",
            // 令和10年分以後
            "2028,  1320000,  990000", "2028,  1320001,  620000",
            "2028, 23500000,  620000",
            // 2,350万円超は、どの年も同じ
            "2024, 23500001,  480000", "2024, 24000001,  320000",
            "2025, 23500001,  480000", "2025, 24000001,  320000",
            "2026, 23500001,  480000", "2026, 24000000,  480000",
            "2026, 24000001,  320000", "2026, 24500000,  320000",
            "2026, 24500001,  160000", "2026, 25000000,  160000",
            "2026, 25000001,       0", "2028, 25000001,       0",
    })
    void basicDeduction(int year, long totalIncomeAmount, long expectedDeduction) {
        TaxEstimate result = estimate(year, totalIncomeAmount + BLUE_RETURN_DEDUCTION, 0);

        assertThat(result.getTaxableIncome()).isEqualByComparingTo(yen(totalIncomeAmount - expectedDeduction));
    }

    @ParameterizedTest(name = "課税所得{0}円 → 所得税{1}円")
    @DisplayName("所得税は速算表どおりに計算し、課税所得の千円未満は切り捨てる")
    @CsvSource({
            "     999,        0",
            "    1000,       50",
            " 1949999,    97450",
            " 1950000,    97500",
            " 3299000,   232400",
            " 3300000,   232500",
            " 6949000,   962300",
            " 6950000,   962500",
            " 7000000,   974000", // 国税庁 No.2260 の具体例
            " 8999000,  1433770",
            " 9000000,  1434000",
            "17999000,  4403670",
            "18000000,  4404000",
            "39999000, 13203600",
            "40000000, 13204000",
            "50000000, 17704000",
    })
    void incomeTaxTable(long taxableIncome, long expectedTax) {
        TaxEstimate result = estimateFor2026TaxableIncome(taxableIncome);

        assertThat(result.getTaxableIncome()).isEqualByComparingTo(yen(taxableIncome));
        assertThat(result.getIncomeTax()).isEqualByComparingTo(yen(expectedTax));
    }

    @ParameterizedTest(name = "{0}年 → 所得税{1}円")
    @DisplayName("収入500万円・経費100万円でも、年によって所得税が変わる")
    @CsvSource({"2024, 189500", "2025, 149500", "2026, 133500"})
    void sameIncomeDifferentYear(int year, long expectedIncomeTax) {
        assertThat(estimate(year, 5_000_000, 1_000_000).getIncomeTax())
                .isEqualByComparingTo(yen(expectedIncomeTax));
    }

    @Test
    @DisplayName("住民税・国保・合計・手取りまで、ひととおり計算できる")
    void fullEstimate() {
        TaxEstimate result = estimate(2026, 5_000_000, 1_000_000);

        assertThat(result.getBusinessProfit()).isEqualByComparingTo("4000000");
        assertThat(result.getTaxableIncome()).isEqualByComparingTo("2310000");       // 400万 - 65万 - 104万
        assertThat(result.getIncomeTax()).isEqualByComparingTo("133500");            // 231万 × 10% - 97,500
        assertThat(result.getResidentTax()).isEqualByComparingTo("292000");          // (400万 - 65万 - 43万) × 10%
        assertThat(result.getNationalHealthInsurance()).isEqualByComparingTo("335000"); // (400万 - 65万) × 10%
        assertThat(result.getTotalTaxAndInsurance()).isEqualByComparingTo("760500");
        assertThat(result.getEstimatedNetProfit()).isEqualByComparingTo("3239500");
    }

    @ParameterizedTest(name = "収入{0}円・経費{1}円")
    @DisplayName("赤字や、青色申告特別控除以下の利益なら、税額は0円でマイナスにならない")
    @CsvSource({"0, 0", "1000000, 3000000", "650000, 0"})
    void noTaxWhenProfitIsSmall(long grossIncome, long totalExpense) {
        TaxEstimate result = estimate(2026, grossIncome, totalExpense);

        assertThat(result.getTaxableIncome()).isEqualByComparingTo("0");
        assertThat(result.getTotalTaxAndInsurance()).isEqualByComparingTo("0");
        assertThat(result.getBusinessProfit()).isGreaterThanOrEqualTo(BigDecimal.ZERO);
    }

    private TaxEstimate estimate(int year, long grossIncome, long totalExpense) {
        return service.estimate(year, yen(grossIncome), yen(totalExpense));
    }

    /** 2026年分で、課税所得がちょうど指定した額になる収入を逆算して計算する。 */
    private TaxEstimate estimateFor2026TaxableIncome(long taxableIncome) {
        long deduction;
        if (taxableIncome + 1_040_000 <= 4_890_000) {
            deduction = 1_040_000;
        } else if (taxableIncome + 670_000 <= 6_550_000) {
            deduction = 670_000;
        } else if (taxableIncome + 620_000 <= 23_500_000) {
            deduction = 620_000;
        } else {
            deduction = 0; // 合計所得金額2,500万円超
        }
        return estimate(2026, taxableIncome + deduction + BLUE_RETURN_DEDUCTION, 0);
    }

    private static BigDecimal yen(long amount) {
        return BigDecimal.valueOf(amount);
    }
}
