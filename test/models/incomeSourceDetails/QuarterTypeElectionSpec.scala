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

package models.incomeSourceDetails

import play.api.libs.json.{JsSuccess, Json}
import testUtils.UnitSpec

class QuarterTypeElectionSpec extends UnitSpec {

  "isStandardQuarterlyReporting" should {
    "recognise standard and calendar reporting and reject unknown types" in {
      QuarterTypeElection("STANDARD", "2026").isStandardQuarterlyReporting shouldBe Some(QuarterTypeStandard)
      QuarterTypeElection("CALENDAR", "2026").isStandardQuarterlyReporting shouldBe Some(QuarterTypeCalendar)
      QuarterTypeElection("UNKNOWN", "2026").isStandardQuarterlyReporting shouldBe None
    }
  }

  "JSON format" should {
    "read and write an election" in {
      val election = QuarterTypeElection("STANDARD", "2026")
      val json = Json.obj("quarterReportingType" -> "STANDARD", "taxYearofElection" -> "2026")

      Json.toJson(election) shouldBe json
      json.validate[QuarterTypeElection] shouldBe JsSuccess(election)
    }

    "reject JSON missing a required field" in {
      Json.obj("quarterReportingType" -> "STANDARD").validate[QuarterTypeElection].isError shouldBe true
    }
  }

  "orderingByTypeName" should {
    "sort missing, calendar and standard reporting types" in {
      val types: List[Option[QuarterReportingType]] = List(Some(QuarterTypeStandard), None, Some(QuarterTypeCalendar))

      types.sorted(QuarterTypeElection.orderingByTypeName) shouldBe List(None, Some(QuarterTypeCalendar), Some(QuarterTypeStandard))
    }
  }
}
