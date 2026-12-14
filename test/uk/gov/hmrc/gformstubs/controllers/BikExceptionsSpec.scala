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

import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec
import play.api.http.Status
import play.api.libs.json.JsValue
import play.api.mvc.Result
import play.api.test.FakeRequest
import play.api.test.Helpers.{ contentAsJson, defaultAwaitTimeout, header, status, stubControllerComponents }

import scala.concurrent.Future

class BikExceptionsSpec extends AnyWordSpec with Matchers {
  private val controller = new BikExceptions(stubControllerComponents())

  private def getBikExceptions(nino: String, employmentSequenceNumber: Option[Int]): Future[Result] =
    controller.getBikExceptions(nino, 2025, employmentSequenceNumber)(
      FakeRequest("GET", "/").withHeaders("correlationId" -> "correlation-id")
    )

  private def sequenceNumbers(json: JsValue): List[Int] =
    (json \ "exceptions").as[List[JsValue]].map(e => (e \ "employmentSequenceNumber").as[Int])

  "getBikExceptions" should {
    "return the exception for an employment that has one" in {
      val result = getBikExceptions("AA222222A", Some(1234561))
      status(result) shouldBe Status.OK
      header("correlationId", result) shouldBe Some("correlation-id")
      sequenceNumbers(contentAsJson(result)) shouldBe List(1234561)
    }

    "return 404 for an employment without an exception" in {
      status(getBikExceptions("AA222222A", Some(2345678))) shouldBe Status.NOT_FOUND
      status(getBikExceptions("AA333333A", Some(1234561))) shouldBe Status.NOT_FOUND
    }

    "return 200 with an empty list for AA444444A employments without an exception" in {
      val result = getBikExceptions("AA444444A", Some(1234561))
      status(result) shouldBe Status.OK
      sequenceNumbers(contentAsJson(result)) shouldBe empty
    }

    "return all exceptions when no employment sequence number is given" in {
      sequenceNumbers(contentAsJson(getBikExceptions("AA444444A", None))) shouldBe List(2345678, 123456)
    }

    "return error responses for the error NINOs" in {
      status(getBikExceptions("AA400400A", Some(1))) shouldBe Status.BAD_REQUEST
      status(getBikExceptions("AA403403A", Some(1))) shouldBe Status.FORBIDDEN
      status(getBikExceptions("AA500500A", Some(1))) shouldBe Status.INTERNAL_SERVER_ERROR
      status(getBikExceptions("AA503503A", Some(1))) shouldBe Status.SERVICE_UNAVAILABLE
    }
  }
}
