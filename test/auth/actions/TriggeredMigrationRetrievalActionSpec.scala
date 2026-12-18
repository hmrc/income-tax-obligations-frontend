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

package auth.actions

import auth.MtdItUser
import auth.actions.AuthActionsTestData.{defaultIncomeSourcesData, getMtdItUser}
import config.{AgentItvcErrorHandler, FrontendAppConfig, ItvcErrorHandler}
import connectors.IncomeTaxCalculationConnector
import enums.TaxYearSummary.CalculationRecord.LATEST
import enums.TaxYearSummary.CalculationType
import enums.TriggeredMigration.Channel.{CustomerLed, HmrcUnconfirmed}
import models.admin.{FeatureSwitch, TriggeredMigration}
import models.incomeSourceDetails.TaxYear
import models.itsaStatus.{ITSAStatus, ITSAStatusResponseModel, ITSAStatusYearOfMigrationModel, StatusDetail, StatusReason}
import models.liabilitycalculation.{Inputs, LiabilityCalculationError, LiabilityCalculationResponse, Metadata, PersonalInformation}
import org.mockito.ArgumentMatchers.{any, anyBoolean, eq as eqTo, nullable}
import org.mockito.Mockito.{mock, verify, verifyNoInteractions, when}
import play.api.mvc.{MessagesControllerComponents, Result, Results}
import play.api.test.Helpers.*
import services.{CustomerFactsUpdateService, DateServiceInterface, ITSAStatusService, YearOfMigrationService}
import testConstants.BaseTestConstants.{testMtditid, testNino}
import testUtils.TestSupport
import uk.gov.hmrc.auth.core.AffinityGroup
import uk.gov.hmrc.auth.core.AffinityGroup.{Agent, Individual}

import scala.concurrent.Future

class TriggeredMigrationRetrievalActionSpec extends TestSupport {

  trait Setup {
    val config: FrontendAppConfig = mock(classOf[FrontendAppConfig])
    val itsaStatusService: ITSAStatusService = mock(classOf[ITSAStatusService])
    val calculationConnector: IncomeTaxCalculationConnector = mock(classOf[IncomeTaxCalculationConnector])
    val yearOfMigrationService: YearOfMigrationService = mock(classOf[YearOfMigrationService])
    val currentDateService: DateServiceInterface = mock(classOf[DateServiceInterface])
    val customerFactsService: CustomerFactsUpdateService = mock(classOf[CustomerFactsUpdateService])
    val individualErrorHandler: ItvcErrorHandler = mock(classOf[ItvcErrorHandler])
    val agentErrorHandler: AgentItvcErrorHandler = mock(classOf[AgentItvcErrorHandler])
    val currentTaxYear = TaxYear(2023, 2024)

    when(config.readFeatureSwitchesFromMongo).thenReturn(true)
    when(config.homePageUrl(anyBoolean(), nullable(classOf[Option[String]]))).thenReturn("/home")
    when(config.triggeredMigrationCompleteStepsUrl(anyBoolean())).thenReturn("/complete-steps")
    when(currentDateService.getCurrentTaxYear).thenReturn(currentTaxYear)
    when(individualErrorHandler.showBadRequestError()(any())).thenReturn(Results.BadRequest("individual bad request"))
    when(agentErrorHandler.showBadRequestError()(any())).thenReturn(Results.BadRequest("agent bad request"))
    when(individualErrorHandler.showInternalServerError()(any())).thenReturn(Results.InternalServerError("individual error"))
    when(agentErrorHandler.showInternalServerError()(any())).thenReturn(Results.InternalServerError("agent error"))

    val action = new TriggeredMigrationRetrievalAction(
      config, itsaStatusService, calculationConnector, yearOfMigrationService, currentDateService, customerFactsService
    )(ec, individualErrorHandler, agentErrorHandler, app.injector.instanceOf[MessagesControllerComponents])

    def user(confirmed: Boolean = false,
             enabled: Boolean = true,
             affinityGroup: AffinityGroup = Individual): MtdItUser[Any] = {
      val incomeSources = defaultIncomeSourcesData.copy(channel = if (confirmed) CustomerLed.getValue else HmrcUnconfirmed.getValue)
      getMtdItUser(affinityGroup, featureSwitches = List(FeatureSwitch(TriggeredMigration, enabled)), incomeSources = incomeSources)(
        fakeRequestWithActiveSession
      )
    }

    def run(request: MtdItUser[Any], isMigrationPage: Boolean): Future[Result] =
      action(isMigrationPage).invokeBlock(request, _ => Future.successful(Results.Ok("continued")))

    def returnStatuses(statuses: List[ITSAStatusResponseModel]): Unit =
      when(itsaStatusService.getITSAStatusDetail(any(), anyBoolean(), anyBoolean())(any(), any(), any()))
        .thenReturn(Future.successful(statuses))

    def statusFor(taxYear: TaxYear, itsaStatus: ITSAStatus.Value): ITSAStatusResponseModel =
      ITSAStatusResponseModel(
        taxYear.shortenTaxYearEnd,
        Some(List(StatusDetail("2023-01-01", itsaStatus, StatusReason.Rollover)))
      )

    def eligibleWithYear(year: Option[String] = Some("2024")): Unit = {
      returnStatuses(List(statusFor(currentTaxYear, ITSAStatus.Voluntary)))
      when(yearOfMigrationService.getYearOfMigration(eqTo(testNino))(any(), any()))
        .thenReturn(Future.successful(ITSAStatusYearOfMigrationModel(year)))
    }

    def returnCalculation(calculationType: CalculationType): Unit = {
      val response = LiabilityCalculationResponse(
        Inputs(PersonalInformation("UK")), Metadata(None, calculationType.value), None, None, None
      )
      when(calculationConnector.getCalculationResponse(eqTo(testMtditid), eqTo(testNino), eqTo("2024"), eqTo(Some(LATEST)))(any(), any()))
        .thenReturn(Future.successful(response))
    }
  }

  "TriggeredMigrationRetrievalAction" should {
    "continue without checking migration status when the feature is disabled" in new Setup {
      val result: Future[Result] = run(user(enabled = false), isMigrationPage = false)

      status(result) shouldBe OK
      contentAsString(result) shouldBe "continued"
      verifyNoInteractions(itsaStatusService, calculationConnector, yearOfMigrationService, customerFactsService)
    }

    "continue for a confirmed user outside the migration page" in new Setup {
      val result: Future[Result] = run(user(confirmed = true), isMigrationPage = false)

      status(result) shouldBe OK
      verifyNoInteractions(itsaStatusService, calculationConnector, yearOfMigrationService, customerFactsService)
    }

    "redirect a confirmed user from the migration page to their home page" in new Setup {
      val result: Future[Result] = run(user(confirmed = true), isMigrationPage = true)

      redirectLocation(result) shouldBe Some("/home")
      verifyNoInteractions(itsaStatusService, calculationConnector, yearOfMigrationService, customerFactsService)
    }

    "allow an eligible user with an uncrystallised calculation onto the migration page" in new Setup {
      eligibleWithYear()
      returnCalculation(CalculationType.InYear)

      val result: Future[Result] = run(user(), isMigrationPage = true)

      status(result) shouldBe OK
      verifyNoInteractions(customerFactsService)
    }

    "redirect an eligible user with no calculation to complete their migration" in new Setup {
      eligibleWithYear()
      when(calculationConnector.getCalculationResponse(eqTo(testMtditid), eqTo(testNino), eqTo("2024"), eqTo(Some(LATEST)))(any(), any()))
        .thenReturn(Future.successful(LiabilityCalculationError(NO_CONTENT, "")))

      val result: Future[Result] = run(user(), isMigrationPage = false)

      redirectLocation(result) shouldBe Some("/complete-steps")
      verifyNoInteractions(customerFactsService)
    }

    Seq(false, true).foreach { isMigrationPage =>
      s"update customer facts for an ineligible user when migration page is $isMigrationPage" in new Setup {
        returnStatuses(List(statusFor(currentTaxYear, ITSAStatus.Annual)))
        when(customerFactsService.updateCustomerFacts(eqTo(testMtditid))(any(), any())).thenReturn(Future.successful(()))

        val result: Future[Result] = run(user(), isMigrationPage)

        if (isMigrationPage) redirectLocation(result) shouldBe Some("/home")
        else status(result) shouldBe OK
        verify(customerFactsService).updateCustomerFacts(eqTo(testMtditid))(any(), any())
        verifyNoInteractions(yearOfMigrationService, calculationConnector)
      }

      s"update customer facts for a crystallised calculation when migration page is $isMigrationPage" in new Setup {
        eligibleWithYear()
        returnCalculation(CalculationType.Crystallisation)
        when(customerFactsService.updateCustomerFacts(eqTo(testMtditid))(any(), any())).thenReturn(Future.successful(()))

        val result: Future[Result] = run(user(), isMigrationPage)

        if (isMigrationPage) redirectLocation(result) shouldBe Some("/home")
        else status(result) shouldBe OK
        verify(customerFactsService).updateCustomerFacts(eqTo(testMtditid))(any(), any())
      }
    }

    Seq(Individual, Agent).foreach { affinityGroup =>
      s"show the appropriate bad request page for $affinityGroup when the migration year is missing" in new Setup {
        eligibleWithYear(None)

        val result: Future[Result] = run(user(affinityGroup = affinityGroup), isMigrationPage = true)

        status(result) shouldBe BAD_REQUEST
        contentAsString(result) shouldBe (if (affinityGroup == Agent) "agent bad request" else "individual bad request")
        verifyNoInteractions(calculationConnector, customerFactsService)
      }

      s"show the appropriate error page for $affinityGroup when the calculation fails" in new Setup {
        eligibleWithYear()
        when(calculationConnector.getCalculationResponse(eqTo(testMtditid), eqTo(testNino), eqTo("2024"), eqTo(Some(LATEST)))(any(), any()))
          .thenReturn(Future.successful(LiabilityCalculationError(INTERNAL_SERVER_ERROR, "error")))

        val result: Future[Result] = run(user(affinityGroup = affinityGroup), isMigrationPage = true)

        status(result) shouldBe INTERNAL_SERVER_ERROR
        contentAsString(result) shouldBe (if (affinityGroup == Agent) "agent error" else "individual error")
        verifyNoInteractions(customerFactsService)
      }

      s"show the appropriate error page for $affinityGroup when no ITSA status is available" in new Setup {
        returnStatuses(Nil)

        val result: Future[Result] = run(user(affinityGroup = affinityGroup), isMigrationPage = true)

        status(result) shouldBe INTERNAL_SERVER_ERROR
        contentAsString(result) shouldBe (if (affinityGroup == Agent) "agent error" else "individual error")
        verifyNoInteractions(yearOfMigrationService, calculationConnector, customerFactsService)
      }
    }

    "show an internal error when only a next-year ITSA status is available" in new Setup {
      returnStatuses(List(statusFor(currentTaxYear.nextYear, ITSAStatus.Voluntary)))

      val result: Future[Result] = run(user(), isMigrationPage = true)

      status(result) shouldBe INTERNAL_SERVER_ERROR
      contentAsString(result) shouldBe "individual error"
      verifyNoInteractions(yearOfMigrationService, calculationConnector, customerFactsService)
    }
  }
}
