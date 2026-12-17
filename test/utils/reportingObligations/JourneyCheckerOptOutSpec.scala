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

package utils.reportingObligations

import config.{AgentItvcErrorHandler, FrontendAppConfig, ItvcErrorHandler}
import controllers.reportingObligations.routes.ReportingFrequencyPageController
import mocks.services.MockOptOutService
import models.incomeSourceDetails.TaxYear
import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.{mock, never, verify, when}
import play.api.mvc.Results
import play.api.test.Helpers.*
import services.reportingObligations.optOut.OptOutService
import testUtils.TestSupport

import scala.concurrent.Future

class JourneyCheckerOptOutSpec extends TestSupport with MockOptOutService {

  private val taxYear = TaxYear(2023, 2024)

  private val checker = new JourneyCheckerOptOut {
    override val appConfig: FrontendAppConfig = app.injector.instanceOf[FrontendAppConfig]
    override val optOutService: OptOutService = mockOptOutService
    override val itvcErrorHandler: ItvcErrorHandler = mock(classOf[ItvcErrorHandler])
    override val itvcErrorHandlerAgent: AgentItvcErrorHandler = mock(classOf[AgentItvcErrorHandler])
  }

  "withSessionData" when {
    "starting a journey" should {
      "run the block after saving the intent" in {
        mockSaveIntent(Future.successful(true))

        val result = checker.withSessionData(isStart = true, taxYear)(Future.successful(Results.Ok("continued")))(
          tsTestUser, headerCarrier, ec
        )

        status(result) shouldBe OK
        contentAsString(result) shouldBe "continued"
        verify(mockOptOutService).saveIntent(eqTo(taxYear))(any(), any())
      }

      Seq(false, true).foreach { isAgent =>
        s"redirect an ${if (isAgent) "agent" else "individual"} if saving the intent fails" in {
          val user = if (isAgent) tsTestUserAgent else tsTestUser
          mockSaveIntent(Future.successful(false))

          val result = checker.withSessionData(isStart = true, taxYear)(fail("The journey block should not run"))(
            user, headerCarrier, ec
          )

          redirectLocation(result) shouldBe Some(ReportingFrequencyPageController.show(isAgent).url)
        }
      }
    }

    "continuing a journey" should {
      "run the block when the saved year matches" in {
        when(mockOptOutService.recallSavedIntent()(any(), any())).thenReturn(Future.successful(Some(taxYear)))

        val result = checker.withSessionData(isStart = false, taxYear)(Future.successful(Results.Ok("continued")))(
          tsTestUser, headerCarrier, ec
        )

        status(result) shouldBe OK
        contentAsString(result) shouldBe "continued"
        verify(mockOptOutService, never()).saveIntent(any())(any(), any())
      }

      Seq(false, true).foreach { isAgent =>
        Seq(None, Some(taxYear.nextYear)).foreach { savedYear =>
          s"redirect an ${if (isAgent) "agent" else "individual"} when the saved year is $savedYear" in {
            val user = if (isAgent) tsTestUserAgent else tsTestUser
            when(mockOptOutService.recallSavedIntent()(any(), any())).thenReturn(Future.successful(savedYear))

            val result = checker.withSessionData(isStart = false, taxYear)(fail("The journey block should not run"))(
              user, headerCarrier, ec
            )

            redirectLocation(result) shouldBe Some(ReportingFrequencyPageController.show(isAgent).url)
          }
        }
      }
    }
  }

  "retrieveIsJourneyComplete" should {
    Seq(false, true).foreach { complete =>
      s"return $complete from the saved journey status" in {
        when(mockOptOutService.fetchJourneyCompleteStatus()(any(), any())).thenReturn(Future.successful(complete))

        checker.retrieveIsJourneyComplete(tsTestUser, headerCarrier, ec).futureValue shouldBe complete
      }
    }
  }

  "setJourneyComplete" should {
    Seq(false, true).foreach { updated =>
      s"return $updated from the session update" in {
        when(mockOptOutService.updateJourneyStatusInSessionData(eqTo(true))(any(), any())).thenReturn(Future.successful(updated))

        checker.setJourneyComplete(tsTestUser, headerCarrier, ec).futureValue shouldBe updated
        verify(mockOptOutService).updateJourneyStatusInSessionData(eqTo(true))(any(), any())
      }
    }
  }
}
