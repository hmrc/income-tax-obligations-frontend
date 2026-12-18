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

import config.FrontendAppConfig
import controllers.reportingObligations.routes.ReportingFrequencyPageController
import mocks.services.MockSignUpService
import models.incomeSourceDetails.TaxYear
import models.reportingObligations.signUp.SignUpSessionData
import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.{never, verify, when}
import play.api.mvc.Results
import play.api.test.Helpers.*
import services.reportingObligations.signUp.SignUpService
import testUtils.TestSupport

import scala.concurrent.Future

class JourneyCheckerSignUpSpec extends TestSupport with MockSignUpService {

  private val taxYear = TaxYear(2023, 2024)

  private val checker = new JourneyCheckerSignUp {
    override val appConfig: FrontendAppConfig = app.injector.instanceOf[FrontendAppConfig]
    override val signUpService: SignUpService = mockSignUpService
  }

  "withSessionData" when {
    "starting a journey" should {
      "run the block after initialising the session and saving the intent" in {
        when(mockSignUpService.initialiseOptInContextData()(any(), any(), any())).thenReturn(Future.successful(true))
        mockSaveIntent(taxYear)

        val result = checker.withSessionData(isStart = true, taxYear)(Future.successful(Results.Ok("continued")))(
          tsTestUser, headerCarrier, ec
        )

        status(result) shouldBe OK
        contentAsString(result) shouldBe "continued"
        verify(mockSignUpService).saveIntent(eqTo(taxYear))(any(), any(), any())
      }

      Seq(false, true).foreach { isAgent =>
        s"redirect an ${if (isAgent) "agent" else "individual"} if session initialisation fails" in {
          val user = if (isAgent) tsTestUserAgent else tsTestUser
          when(mockSignUpService.initialiseOptInContextData()(any(), any(), any())).thenReturn(Future.successful(false))

          val result = checker.withSessionData(isStart = true, taxYear)(fail("The journey block should not run"))(
            user, headerCarrier, ec
          )

          redirectLocation(result) shouldBe Some(ReportingFrequencyPageController.show(isAgent).url)
          verify(mockSignUpService, never()).saveIntent(any())(any(), any(), any())
        }

        s"redirect an ${if (isAgent) "agent" else "individual"} if saving the intent fails" in {
          val user = if (isAgent) tsTestUserAgent else tsTestUser
          when(mockSignUpService.initialiseOptInContextData()(any(), any(), any())).thenReturn(Future.successful(true))
          mockSaveIntent(taxYear, isSuccessful = false)

          val result = checker.withSessionData(isStart = true, taxYear)(fail("The journey block should not run"))(
            user, headerCarrier, ec
          )

          redirectLocation(result) shouldBe Some(ReportingFrequencyPageController.show(isAgent).url)
        }
      }
    }

    "continuing a journey" should {
      "run the block when the saved year matches" in {
        mockFetchSavedChosenTaxYear(Some(taxYear))

        val result = checker.withSessionData(isStart = false, taxYear)(Future.successful(Results.Ok("continued")))(
          tsTestUser, headerCarrier, ec
        )

        status(result) shouldBe OK
        contentAsString(result) shouldBe "continued"
        verify(mockSignUpService, never()).initialiseOptInContextData()(any(), any(), any())
      }

      Seq(false, true).foreach { isAgent =>
        Seq(None, Some(taxYear.nextYear)).foreach { savedYear =>
          s"redirect an ${if (isAgent) "agent" else "individual"} when the saved year is $savedYear" in {
            val user = if (isAgent) tsTestUserAgent else tsTestUser
            mockFetchSavedChosenTaxYear(savedYear)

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
    val cases = Seq(
      None -> false,
      Some(SignUpSessionData(None, None, None)) -> false,
      Some(SignUpSessionData(None, None, Some(false))) -> false,
      Some(SignUpSessionData(None, None, Some(true))) -> true
    )

    cases.foreach { case (sessionData, expected) =>
      s"return $expected for session data $sessionData" in {
        when(mockSignUpService.fetchSavedSignUpSessionData()(any(), any(), any())).thenReturn(Future.successful(sessionData))

        checker.retrieveIsJourneyComplete(tsTestUser, headerCarrier, ec).futureValue shouldBe expected
      }
    }
  }

  "setJourneyComplete" should {
    Seq(false, true).foreach { updated =>
      s"return $updated from the session update" in {
        when(mockSignUpService.updateJourneyStatusInSessionData(eqTo(true))(any(), any(), any()))
          .thenReturn(Future.successful(updated))

        checker.setJourneyComplete(tsTestUser, headerCarrier, ec).futureValue shouldBe updated
        verify(mockSignUpService).updateJourneyStatusInSessionData(eqTo(true))(any(), any(), any())
      }
    }
  }
}
