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

package uk.gov.hmrc.gformstubs.controllers

import play.api.libs.json.{ JsObject, Json }
import play.api.mvc.{ AbstractController, Action, AnyContent, ControllerComponents, Result }

import javax.inject.{ Inject, Singleton }
import scala.concurrent.Future

/** Stubs the HIP "Get Mandated Payroll Benefit in Kind (PBIK) Exceptions" API.
  *
  * The NINOs and employment sequence numbers align with the EmploymentDetails stub, so a form can look up
  * employments and then check each employment for an exception:
  *
  *   - AA111111A: 1234561 (Acme) has an exception
  *   - AA222222A: 1234561 (Acme) has an exception, 2345678 (Smith Holdings) has none
  *   - AA333333A: no exceptions for any employment
  *   - AA444444A: 1234561 (Acme) has none (200 with an empty list), 2345678 (Smith Holdings) has an ended
  *     exception, 123456 (Acme 2) has an exception
  *   - AA303030A: malformed response (exception without required fields)
  *   - AA101010A: 200 with an empty exceptions list
  *   - AA202020A: 200 with an empty object
  *   - AA400400A / AA403403A / AA500500A / AA503503A: error responses
  *   - any other NINO: 404 Not Found (no exceptions)
  */
@Singleton
class BikExceptions @Inject() (controllerComponents: ControllerComponents)
    extends AbstractController(controllerComponents) {

  private def bikException(
    employmentSequenceNumber: Int,
    employerReference: String,
    employmentIdentifier: String,
    payeSchemeOperatorName: String,
    worksNumber: String,
    startDate: String,
    endDate: Option[String] = None
  ): JsObject =
    Json.obj(
      "employmentSequenceNumber" -> employmentSequenceNumber,
      "employerReference"        -> employerReference,
      "employmentIdentifier"     -> employmentIdentifier,
      "payeSchemeOperatorName"   -> payeSchemeOperatorName,
      "worksNumber"              -> worksNumber,
      "startDate"                -> startDate
    ) ++ endDate.fold(Json.obj())(date => Json.obj("endDate" -> date))

  private def exceptionsFor(nino: String, taxYear: Int): Option[List[JsObject]] = nino match {
    case "AA111111A" =>
      Some(List(bikException(1234561, "123/AA1111", "0010012345678", "Acme", "ACME01", s"$taxYear-04-06")))
    case "AA222222A" =>
      Some(List(bikException(1234561, "123/AA1111", "0010012345678", "Acme", "ACME01", s"$taxYear-04-06")))
    case "AA444444A" =>
      Some(
        List(
          bikException(
            2345678,
            "009/BB4444",
            "0010012345679",
            "Smith Holdings",
            "SMITH01",
            s"$taxYear-04-06",
            Some(s"${taxYear + 1}-01-31")
          ),
          bikException(123456, "07/AA5555", "0010012345680", "Acme 2", "ACME09", s"$taxYear-05-01")
        )
      )
    case "AA101010A" => Some(List.empty)
    case _           => None
  }

  private def exceptionsResponse(nino: String, taxYear: Int, exceptions: List[JsObject]): Result =
    Ok(Json.obj("identifier" -> nino, "taxYear" -> taxYear, "exceptions" -> exceptions))

  private val notFound: Result = NotFound(Json.obj("code" -> "404", "reason" -> "Not Found"))

  private def hipOriginFailure(reason: String): JsObject =
    Json.obj(
      "origin"   -> "HIP",
      "response" -> Json.obj("failures" -> Json.arr(Json.obj("type" -> "HIP", "reason" -> reason)))
    )

  def getBikExceptions(nino: String, taxYear: Int, employmentSequenceNumber: Option[Int]): Action[AnyContent] =
    Action.async { request =>
      val ninoUC = nino.toUpperCase

      val result: Result = ninoUC match {
        case "AA202020A" => Ok(Json.obj())
        case "AA303030A" =>
          Ok(
            Json.obj(
              "identifier" -> ninoUC,
              "taxYear"    -> taxYear,
              "exceptions" -> Json.arr(Json.obj("payeSchemeOperatorName" -> "Acme"))
            )
          )
        case "AA400400A" =>
          BadRequest(
            Json.obj(
              "origin" -> "HoD",
              "response" -> Json.obj(
                "failures" -> Json.arr(
                  Json.obj(
                    "code"   -> "400.1",
                    "reason" -> "Constraint violation: Invalid/Missing input parameter: identifier"
                  )
                )
              )
            )
          )
        case "AA403403A" => Forbidden(Json.obj("code" -> "403.2", "reason" -> "Forbidden"))
        case "AA500500A" => InternalServerError(hipOriginFailure("Internal Server Error"))
        case "AA503503A" => ServiceUnavailable(hipOriginFailure("Service Unavailable"))
        case _ =>
          exceptionsFor(ninoUC, taxYear) match {
            case None => notFound
            case Some(exceptions) if exceptions.isEmpty =>
              exceptionsResponse(ninoUC, taxYear, exceptions)
            case Some(exceptions) =>
              val matching = employmentSequenceNumber.fold(exceptions)(seq =>
                exceptions.filter(e => (e \ "employmentSequenceNumber").as[Int] == seq)
              )
              // AA444444A demonstrates HIP returning 200 with an empty list rather than 404
              if (matching.isEmpty && ninoUC != "AA444444A") notFound
              else exceptionsResponse(ninoUC, taxYear, matching)
          }
      }

      Future.successful(
        request.headers
          .get("correlationId")
          .fold(result)(correlationId => result.withHeaders("correlationId" -> correlationId))
      )
    }
}
