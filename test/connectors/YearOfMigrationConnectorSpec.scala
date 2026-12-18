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

package connectors

import config.FrontendAppConfig
import mocks.MockHttpV2
import models.itsaStatus.{ITSAStatusResponseError, ITSAStatusYearOfMigrationModel}
import org.mockito.ArgumentMatchers
import org.mockito.Mockito.when
import play.api.Configuration
import play.api.http.Status.{BAD_GATEWAY, BAD_REQUEST, INTERNAL_SERVER_ERROR, NOT_FOUND, OK, SERVICE_UNAVAILABLE}
import play.api.libs.json.Json
import testConstants.BaseTestConstants.*
import testUtils.TestSupport
import uk.gov.hmrc.http.HttpResponse
import uk.gov.hmrc.play.bootstrap.config.ServicesConfig

class YearOfMigrationConnectorSpec extends TestSupport with MockHttpV2 {

  trait Setup {
    val url = s"http://localhost:9999/income-tax-obligations/year-of-migration/$testNino"
    val appConfig: FrontendAppConfig = new FrontendAppConfig(app.injector.instanceOf[ServicesConfig], app.injector.instanceOf[Configuration]) {
      override lazy val incomeTaxObligationsService: String = "http://localhost:9999"
    }
    val connector = new YearOfMigrationConnector(mockHttpClientV2, appConfig)

    when(mockRequestBuilder.transform(ArgumentMatchers.any())).thenReturn(mockRequestBuilder)
  }

  "getYearOfMigration" should {
    "return the migration year for a valid response" in new Setup {
      setupMockHttpV2Get(url)(HttpResponse(OK, json = Json.obj("yearOfMigrationEndYear" -> "2026"), headers = Map.empty))

      connector.getYearOfMigration(testNino).futureValue shouldBe Right(ITSAStatusYearOfMigrationModel(Some("2026")))
    }

    "return no migration year when the response has no year" in new Setup {
      setupMockHttpV2Get(url)(HttpResponse(OK, json = Json.obj(), headers = Map.empty))

      connector.getYearOfMigration(testNino).futureValue shouldBe Right(ITSAStatusYearOfMigrationModel(None))
    }

    "return an error for invalid JSON" in new Setup {
      setupMockHttpV2Get(url)(HttpResponse(OK, json = Json.obj("yearOfMigrationEndYear" -> 2026), headers = Map.empty))

      connector.getYearOfMigration(testNino).futureValue shouldBe
        Left(ITSAStatusResponseError(INTERNAL_SERVER_ERROR, "Json validation error parsing year of migration response"))
    }

    "return no migration year when the response is not found" in new Setup {
      setupMockHttpV2Get(url)(HttpResponse(NOT_FOUND, body = "Not found"))

      connector.getYearOfMigration(testNino).futureValue shouldBe Right(ITSAStatusYearOfMigrationModel(None))
    }

    Seq(BAD_REQUEST, INTERNAL_SERVER_ERROR, BAD_GATEWAY, SERVICE_UNAVAILABLE).foreach { status =>
      s"return the error response for status $status" in new Setup {
        setupMockHttpV2Get(url)(HttpResponse(status, body = "Error Message"))

        connector.getYearOfMigration(testNino).futureValue shouldBe Left(ITSAStatusResponseError(status, "Error Message"))
      }
    }

    "propagate a failed request" in new Setup {
      setupMockFailedHttpV2Get[HttpResponse](url)

      connector.getYearOfMigration(testNino).failed.futureValue.getMessage shouldBe "unknown error"
    }
  }
}
