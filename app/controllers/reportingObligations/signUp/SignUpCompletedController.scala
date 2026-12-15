/*
 * Copyright 2025 HM Revenue & Customs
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

package controllers.reportingObligations.signUp

import auth.{AuthActions, MtdItUser}
import com.google.inject.Inject
import config.{AgentItvcErrorHandler, FrontendAppConfig, ItvcErrorHandler}
import config.featureswitch.FeatureSwitching
import models.itsaStatus.ITSAStatus
import models.reportingObligations.signUp.SignUpCompletedViewModel
import play.api.Logging
import play.api.i18n.I18nSupport
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents, Result}
import uk.gov.hmrc.play.bootstrap.frontend.controller.FrontendController
import views.html.reportingObligations.signUp.SignUpCompletedView
import services.reportingObligations.signUp.SignUpService
import utils.reportingObligations.{JourneyCheckerSignUp, ReportingObligationsUtils}
import utils.MtdConstants
import services.DateServiceInterface

import javax.inject.Singleton
import scala.concurrent.{ExecutionContext, Future}

@Singleton
class SignUpCompletedController @Inject()(val view: SignUpCompletedView,
                                          val signUpService: SignUpService,
                                          val authActions: AuthActions,
                                          val itvcErrorHandler: ItvcErrorHandler,
                                          val itvcErrorHandlerAgent: AgentItvcErrorHandler)
                                         (implicit val appConfig: FrontendAppConfig,
                                          mcc: MessagesControllerComponents,
                                          val ec: ExecutionContext,
                                          val dateService: DateServiceInterface)
  extends FrontendController(mcc) with FeatureSwitching with I18nSupport with ReportingObligationsUtils with JourneyCheckerSignUp with Logging with MtdConstants{

  private val errorHandler = (isAgent: Boolean) => if (isAgent) itvcErrorHandlerAgent else itvcErrorHandler

  private def withRecover(isAgent: Boolean)(code: => Future[Result])(implicit mtdItUser: MtdItUser[_]): Future[Result] = {
    code.recover {
      case ex: Exception =>
        logger.error(s"request failed :: $ex")
        errorHandler(isAgent).showInternalServerError()
    }
  }

  def show(isAgent: Boolean): Action[AnyContent] = {
    authActions.asMTDIndividualOrAgentWithClient(isAgent).async { implicit user =>
      withSignUpRFChecks {
        withRecover(isAgent) {
          for {
            proposition <- signUpService.fetchSignUpProposition()
            intent <- signUpService.fetchSavedChosenTaxYear()
            _ <- setJourneyComplete
          } yield {
            intent.map { signUpTaxYear =>
              val model = SignUpCompletedViewModel(
                isAgent = isAgent,
                signUpTaxYear = signUpTaxYear,
                isCurrentYear = proposition.isCurrentTaxYear(signUpTaxYear),
                isCurrentYearAnnual = proposition.currentTaxYear.status == ITSAStatus.Annual,
                isNextYearMandated = proposition.nextTaxYear.status == ITSAStatus.Mandated,
                mtdConstants = getCurrentMtdThreshold()
              )

              Ok(view(model, getMtdThreshold))
            }.getOrElse(errorHandler(isAgent).showInternalServerError())
          }
        }
      }
    }
  }
}
