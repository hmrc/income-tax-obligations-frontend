/*
 * Copyright 2026 HM Revenue & Customs
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package models.liabilityCalculation

import models.liabilitycalculation.{Calculation, EmploymentAndPensionsIncome, GiftAid, HighIncomeChildBenefitCharge, IncomeSummaryTotals, PartnerIncome, PensionContributionDetail, PensionContributionReliefs, StudentLoan}
import play.api.libs.json.{JsSuccess, Json}
import testUtils.UnitSpec

class CalculationJsonSpec extends UnitSpec {

  private val calculation = Calculation(
    partnerIncome = Some(PartnerIncome(BigDecimal(12000))),
    giftAid = Some(GiftAid(grossGiftAidPayments = 500, giftAidTax = BigDecimal(100))),
    studentLoans = Some(Seq(StudentLoan(
      planType = Some("02"),
      studentLoanTotalIncomeAmount = Some(BigDecimal(45000)),
      studentLoanRepaymentAmount = Some(BigDecimal(1800))
    ))),
    employmentAndPensionsIncome = Some(EmploymentAndPensionsIncome(
      totalPayeEmploymentAndLumpSumIncome = Some(BigDecimal(40000)),
      totalOccupationalPensionIncome = Some(BigDecimal(5000)),
      totalBenefitsInKind = Some(BigDecimal(1000))
    )),
    incomeSummaryTotals = Some(IncomeSummaryTotals(
      totalSelfEmploymentProfit = Some(15000),
      totalPropertyProfit = Some(5000)
    )),
    highIncomeChildBenefitCharge = Some(HighIncomeChildBenefitCharge(
      adjustedNetIncome = BigDecimal(65000),
      amountOfChildBenefitReceived = BigDecimal(1200),
      incomeThreshold = BigDecimal(60000),
      childBenefitChargeTaper = BigDecimal(200),
      rate = 25,
      highIncomeChildBenefitCharge = BigDecimal(300)
    )),
    pensionContributionReliefs = Some(PensionContributionReliefs(
      totalPensionContributionReliefs = BigDecimal(1500),
      pensionContributionDetail = PensionContributionDetail(Some(BigDecimal(1000)), Some(BigDecimal(500)))
    ))
  )

  private val json = Json.obj(
    "partnerIncome" -> Json.obj("totalPartnerIncome" -> 12000),
    "giftAid" -> Json.obj(
      "grossGiftAidPayments" -> 500,
      "giftAidTax" -> 100
    ),
    "studentLoans" -> Json.arr(Json.obj(
      "planType" -> "02",
      "studentLoanTotalIncomeAmount" -> 45000,
      "studentLoanRepaymentAmount" -> 1800
    )),
    "employmentAndPensionsIncome" -> Json.obj(
      "totalPayeEmploymentAndLumpSumIncome" -> 40000,
      "totalOccupationalPensionIncome" -> 5000,
      "totalBenefitsInKind" -> 1000
    ),
    "incomeSummaryTotals" -> Json.obj(
      "totalSelfEmploymentProfit" -> 15000,
      "totalPropertyProfit" -> 5000
    ),
    "highIncomeChildBenefitCharge" -> Json.obj(
      "adjustedNetIncome" -> 65000,
      "amountOfChildBenefitReceived" -> 1200,
      "incomeThreshold" -> 60000,
      "childBenefitChargeTaper" -> 200,
      "rate" -> 25,
      "highIncomeChildBenefitCharge" -> 300
    ),
    "pensionContributionReliefs" -> Json.obj(
      "totalPensionContributionReliefs" -> 1500,
      "pensionContributionDetail" -> Json.obj(
        "regularPensionContributions" -> 1000,
        "oneOffPensionContributionsPaid" -> 500
      )
    )
  )

  "Calculation JSON format" should {
    "read a calculation" in {
      json.validate[Calculation] shouldBe JsSuccess(calculation)
    }

    "write a calculation" in {
      Json.toJson(calculation) shouldBe json
    }
  }
}
