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
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.when
import play.api.Configuration
import play.api.http.Status.{BAD_GATEWAY, BAD_REQUEST, INTERNAL_SERVER_ERROR, OK, SERVICE_UNAVAILABLE}
import testConstants.BaseTestConstants.testMtditid
import testUtils.TestSupport
import uk.gov.hmrc.http.HttpResponse
import uk.gov.hmrc.play.bootstrap.config.ServicesConfig

import scala.concurrent.Future

class CustomerFactsUpdateConnectorSpec extends TestSupport with MockHttpV2 {

  trait Setup {
    val url = s"http://localhost:9999/income-tax-business-details/customer-facts/update/$testMtditid"
    val appConfig: FrontendAppConfig =
      new FrontendAppConfig(app.injector.instanceOf[ServicesConfig], app.injector.instanceOf[Configuration]) {
        override lazy val incomeTaxBusinessDetailsBaseUrl: String = "http://localhost:9999"
      }
    val connector = new CustomerFactsUpdateConnector(mockHttpClientV2, appConfig)
  }

  "updateCustomerFacts" should {
    "return the response for a successful update" in new Setup {
      val response = HttpResponse(OK, body = "Updated")
      setupMockHttpV2Put(url)(response)

      connector.updateCustomerFacts(testMtditid).futureValue shouldBe response
    }

    Seq(BAD_REQUEST, INTERNAL_SERVER_ERROR, BAD_GATEWAY, SERVICE_UNAVAILABLE).foreach { status =>
      s"return the error response for status $status" in new Setup {
        val response = HttpResponse(status, body = "Error Message")
        setupMockHttpV2Put(url)(response)

        connector.updateCustomerFacts(testMtditid).futureValue shouldBe response
      }
    }

    "propagate a failed request" in new Setup {
      val failure = new RuntimeException("Request failed")
      setupMockHttpV2Put(url)(HttpResponse(OK, body = ""))
      when(mockRequestBuilder.execute[HttpResponse](any(), any())).thenReturn(Future.failed(failure))

      connector.updateCustomerFacts(testMtditid).failed.futureValue shouldBe failure
    }
  }
}
