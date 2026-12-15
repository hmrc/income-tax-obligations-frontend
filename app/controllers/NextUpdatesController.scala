/*
 * Copyright 2023 HM Revenue & Customs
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

package controllers

import auth.{AuthActions, MtdItUser}
import models.audit.NextUpdatesAuditing.NextUpdatesAuditModel
import config.{AgentItvcErrorHandler, FrontendAppConfig, ItvcErrorHandler, ShowInternalServerError}
import config.featureswitch.FeatureSwitching
import models.admin.{OptOutFs, PenaltiesAndAppeals}
import models.obligations.ObligationsModel
import views.html.nextUpdates.{NextUpdatesOptOutView, NoNextUpdatesView}
import play.api.Logging
import play.api.i18n.I18nSupport
import play.api.mvc.*
import services.{AuditingService, NextUpdatesService}
import services.reportingObligations.optOut.OptOutService
import uk.gov.hmrc.http.HeaderCarrier
import uk.gov.hmrc.play.bootstrap.frontend.controller.FrontendController
import utils.MtdConstants
import services.DateServiceInterface

import javax.inject.{Inject, Singleton}
import scala.concurrent.{ExecutionContext, Future}

@Singleton
class NextUpdatesController @Inject()(
                                       noNextUpdatesView: NoNextUpdatesView,
                                       nextUpdatesOptOutView: NextUpdatesOptOutView,
                                       auditingService: AuditingService,
                                       nextUpdatesService: NextUpdatesService,
                                       itvcErrorHandler: ItvcErrorHandler,
                                       optOutService: OptOutService,
                                       val appConfig: FrontendAppConfig,
                                       val authActions: AuthActions,
                                       val dateService: DateServiceInterface
                                     )
                                     (
                                       implicit mcc: MessagesControllerComponents,
                                       val agentItvcErrorHandler: AgentItvcErrorHandler,
                                       val ec: ExecutionContext
                                     )
  extends FrontendController(mcc) with FeatureSwitching with I18nSupport with Logging with MtdConstants {

  private def hasAnyIncomeSource(action: => Future[Result])(implicit user: MtdItUser[_], origin: Option[String]): Future[Result] = {

    if (user.incomeSources.hasBusinessIncome || user.incomeSources.hasPropertyIncome) {
      action
    } else {
      Future.successful(Ok(noNextUpdatesView(backUrl = appConfig.individualHomeUrlWithOrigin(origin))))
    }
  }

  private def getNextUpdates(backUrl: String, isAgent: Boolean, errorHandler: ShowInternalServerError, origin: Option[String] = None)
                            (implicit user: MtdItUser[_]): Future[Result] = {

    hasAnyIncomeSource {
      for {
        nextUpdates <- nextUpdatesService.getOpenObligations().map {
          case obligations: ObligationsModel => obligations
          case _ => ObligationsModel(Nil)
        }
        isOptOutEnabled = isEnabled(OptOutFs)

        result <- nextUpdates.obligations match {
          case Nil =>
            logger.warn(s"${if (isAgent) "Agent - " else ""} No open obligations found for user.")
            Future.successful(errorHandler.showInternalServerError())
          case _ =>
            auditNextUpdates(user, isAgent, origin)

            val optOutSetup = {
              for {
                (checks, optOutProposition) <- optOutService.nextUpdatesPageChecksAndProposition()
                viewModel = nextUpdatesService.getNextUpdatesViewModel(nextUpdates)
              } yield {
                Ok(
                  nextUpdatesOptOutView(
                    viewModel = viewModel,
                    checks = checks,
                    optOutProposition = optOutProposition,
                    backUrl = backUrl,
                    isSupportingAgent = user.isSupportingAgent,
                    origin = origin,
                    taxYearStatusesCyNy = (optOutProposition.currentTaxYear.status, optOutProposition.nextTaxYear.status),
                    penaltyAndAppealEnabled = isEnabled(PenaltiesAndAppeals),
                    MtdConstants = getCurrentMtdThreshold()(appConfig)
                  )
                )
              }
            }.recoverWith {
              case ex =>
                logger.error(s"Failed to retrieve quarterly reporting content checks: ${ex.getMessage}")
                Future.successful(errorHandler.showInternalServerError())
            }
            optOutSetup
        }
      } yield result
    }(user, origin)
  }


  def show(origin: Option[String] = None): Action[AnyContent] = authActions.asMTDIndividual().async { implicit user =>
    getNextUpdates(
      backUrl = appConfig.individualHomeUrlWithOrigin(origin),
      isAgent = false,
      errorHandler = itvcErrorHandler,
      origin = origin
    )
  }

  def showAgent: Action[AnyContent] = authActions.asMTDAgentWithConfirmedClient().async  {
    implicit mtdItUser =>
      getNextUpdates(
        backUrl = appConfig.agentHomeUrl(),
        isAgent = true,
        errorHandler = agentItvcErrorHandler,
        origin = None
      )
  }

  private def auditNextUpdates[A](user: MtdItUser[A], isAgent: Boolean, origin: Option[String])(implicit hc: HeaderCarrier, request: Request[_]): Unit =
    auditingService.extendedAudit(NextUpdatesAuditModel(user), Some(if isAgent then routes.NextUpdatesController.showAgent().url else routes.NextUpdatesController.show(origin).url))
}