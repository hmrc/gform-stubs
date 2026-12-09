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

package uk.gov.hmrc.gformstubs.controllers

import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec
import org.scalatestplus.play.guice.GuiceOneAppPerSuite
import play.api.http.Status
import play.api.libs.json.{ JsArray, JsDefined, JsNull, JsValue, Json }
import play.api.mvc.Result
import play.api.test.FakeRequest
import play.api.test.Helpers.{ contentAsJson, contentType, defaultAwaitTimeout, status, stubControllerComponents }

import scala.concurrent.Future

class ContainerManagedArchitectureSpec extends AnyWordSpec with Matchers with GuiceOneAppPerSuite {
  val fakeRequest = FakeRequest("POST", "/")

  "postVatParcelsC2C" should {
    "return 200 with simple response" in {
      val controller: ContainerManagedArchitecture = new ContainerManagedArchitecture(stubControllerComponents())
      val result: Future[Result] = controller.postVatParcelsC2C()(fakeRequest)
      status(result) shouldBe Status.OK
      contentType(result) shouldBe Some("application/json")
      (contentAsJson(result) \ "success" \ "processingDate") match {
        case JsDefined(_) => assert(true)
        case _            => assert(false)
      }
    }
  }

  "podAuthorisationDetails" should {
    val controller: ContainerManagedArchitecture = new ContainerManagedArchitecture(stubControllerComponents())

    def podAuthorisationDetails(podReference: String): Future[Result] =
      controller.podAuthorisationDetails(podReference)(FakeRequest("GET", "/"))

    def assertErrorDetail(
      podReference: String,
      expectedStatus: Int,
      expectedErrorCode: String,
      expectedMessage: String,
      expectedSource: String
    ) = {
      val correlationId = "f92d12cd-7087-42b9-b7ae-b32665c5dc31"
      val result =
        controller.podAuthorisationDetails(podReference)(
          FakeRequest("GET", "/").withHeaders("X-Correlation-Id" -> correlationId)
        )

      status(result) shouldBe expectedStatus
      contentType(result) shouldBe Some("application/json")
      val errorDetail = contentAsJson(result) \ "errorDetail"
      (errorDetail \ "errorCode").as[String] shouldBe expectedErrorCode
      (errorDetail \ "errorMessage").as[String] shouldBe expectedMessage
      (errorDetail \ "source").as[String] shouldBe expectedSource
      (errorDetail \ "sourceFaultDetail" \ "detail").as[List[String]] should not be empty
      (errorDetail \ "correlationId").as[String] shouldBe correlationId
      (errorDetail \ "timestamp").as[String] should not be empty
    }

    def goodsItems(json: JsValue): List[(String, String)] =
      (json \ "podFtaDetails" \ "goodsItems").as[JsArray].value.toList.map { item =>
        (item \ "hs4Code").as[String] -> (item \ "goodsDescription").as[String]
      }

    "return an EIS 400 validation error for a malformed pod reference" in {
      assertErrorDetail("POD12345", Status.BAD_REQUEST, "400", "Invalid JSON document.", "journey-fta04a-service-camel")
    }

    "return a backend 404 wrapped in a 500 for POD123456789000" in {
      assertErrorDetail("POD123456789000", Status.INTERNAL_SERVER_ERROR, "404", "Resource not found.", "Backend")
    }

    "return 200 with optional fields omitted for POD123456789002" in {
      val result = podAuthorisationDetails("POD123456789002")

      status(result) shouldBe Status.OK
      contentType(result) shouldBe Some("application/json")
      val json = contentAsJson(result)
      (json \ "generalDecisionDetails" \ "emailConsent").as[Boolean] shouldBe false
      (json \ "generalDecisionDetails" \ "welshCommunications").as[Boolean] shouldBe true
      (json \ "exporterDetails" \ "ukAddress" \ "name").toOption shouldBe None
      (json \ "exporterDetails" \ "ukAddress" \ "postCode").toOption shouldBe None
      (json \ "exporterDetails" \ "ukAddress" \ "countryCode").toOption shouldBe None
      (json \ "yourDetails" \ "telephoneNumber").toOption shouldBe None
      (json \ "podFtaDetails" \ "exporterActivity").as[String] shouldBe "Production"
      goodsItems(json) shouldBe List("2202" -> "Soft Drinks")
    }

    "return a backend 500 wrapped in a 500 for POD123456789004" in {
      assertErrorDetail(
        "POD123456789004",
        Status.INTERNAL_SERVER_ERROR,
        "500",
        "An internal error has occurred.",
        "Backend"
      )
    }

    "return an EIS 503 for POD123456789005" in {
      assertErrorDetail(
        "POD123456789005",
        Status.SERVICE_UNAVAILABLE,
        "503",
        "Service unavailable.",
        "journey-fta04a-service-camel"
      )
    }

    "return 200 with the full response for any other well-formed pod reference" in {
      val result = podAuthorisationDetails("POD112233445566")

      status(result) shouldBe Status.OK
      contentType(result) shouldBe Some("application/json")
      val json = contentAsJson(result)
      (json \ "generalDecisionDetails" \ "emailConsent").as[Boolean] shouldBe true
      (json \ "generalDecisionDetails" \ "welshCommunications").as[Boolean] shouldBe false
      (json \ "exporterDetails" \ "eori").as[String] shouldBe "GB523456789586000"
      (json \ "exporterDetails" \ "ukAddress" \ "name").as[String] shouldBe "Rose Cottage"
      (json \ "yourDetails" \ "telephoneNumber").as[String] shouldBe "0161 528467"
      (json \ "podFtaDetails" \ "exporterActivity").as[String] shouldBe "Trading"
      (json \ "podFtaDetails" \ "version").as[Int] shouldBe 1
      (json \ "podFtaDetails" \ "lastPodAuthModifiedDate").as[String] shouldBe "2026-10-05T22:28:58.303182443Z"
      goodsItems(json) shouldBe List("1900" -> "Soft Drinks", "1905" -> "Biscuits")
    }
  }

  "verifyPodStatus" should {
    val controller: ContainerManagedArchitecture = new ContainerManagedArchitecture(stubControllerComponents())

    "return a not-found match response for POD123456789000" in {
      val result = controller.verifyPodStatus("POD123456789000")(FakeRequest("GET", "/"))

      status(result) shouldBe Status.OK
      contentType(result) shouldBe Some("application/json")
      contentAsJson(result) shouldBe Json.obj(
        "matchFound" -> false,
        "matchNotFoundReason" ->
          "No authorisation was found with an authorisation reference number matching supplied Pod Reference POD123456789000"
      )
    }

    "return an invalid registration response for POD123456789001" in {
      val result = controller.verifyPodStatus("POD123456789001")(FakeRequest("GET", "/"))

      status(result) shouldBe Status.OK
      contentAsJson(result) shouldBe Json.obj(
        "matchFound"                  -> true,
        "exporterCompanyName"         -> "Acme Limited",
        "podReference"                -> "POD123456789001",
        "currentRegistrationStatus"   -> "NOT_VALID",
        "registrationValidityPeriods" -> Json.arr()
      )
    }

    "return a valid registration response for POD123456789002" in {
      val result = controller.verifyPodStatus("POD123456789002")(FakeRequest("GET", "/"))

      status(result) shouldBe Status.OK
      contentAsJson(result) shouldBe Json.obj(
        "matchFound"                -> true,
        "exporterCompanyName"       -> "Acme Incorporated",
        "podReference"              -> "POD123456789002",
        "currentRegistrationStatus" -> "VALID",
        "registrationValidityPeriods" -> Json.arr(
          Json.obj("status" -> "VALID", "validFrom" -> "2026-08-01", "validTo" -> JsNull)
        )
      )
    }

    "return the default valid registration response for another well-formed reference" in {
      val result = controller.verifyPodStatus("POD123456789003")(FakeRequest("GET", "/"))

      status(result) shouldBe Status.OK
      contentAsJson(result) shouldBe Json.obj(
        "matchFound"                -> true,
        "exporterCompanyName"       -> "Acme Partners & Co",
        "podReference"              -> "POD123456789003",
        "currentRegistrationStatus" -> "VALID",
        "registrationValidityPeriods" -> Json.arr(
          Json.obj("status" -> "VALID", "validFrom"     -> "2026-01-01", "validTo" -> "2026-04-24"),
          Json.obj("status" -> "NOT_VALID", "validFrom" -> "2026-06-01", "validTo" -> "2026-08-31"),
          Json.obj("status" -> "VALID", "validFrom"     -> "2026-09-01", "validTo" -> JsNull)
        )
      )
    }

    "return a backend error for a malformed reference and include its correlation ID" in {
      val correlationId = "test-correlation-id"
      val request = FakeRequest("GET", "/").withHeaders("X-Correlation-Id" -> correlationId)
      val result = controller.verifyPodStatus("invalid")(request)

      status(result) shouldBe Status.INTERNAL_SERVER_ERROR
      contentType(result) shouldBe Some("application/json")
      val errorDetail = contentAsJson(result) \ "errorDetail"
      (errorDetail \ "errorCode").as[String] shouldBe "500"
      (errorDetail \ "errorMessage").as[String] should include("verifystatus/invalid")
      (errorDetail \ "source").as[String] shouldBe "Backend"
      ((errorDetail \ "sourceFaultDetail" \ "businessFailure" \ "podReference").as[String]) shouldBe "invalid"
      ((errorDetail \ "sourceFaultDetail" \ "businessFailure" \ "failureCode").as[String]) shouldBe "2"
      ((errorDetail \ "sourceFaultDetail" \ "businessFailure" \ "validationMessage").as[String]) should include(
        "does not conform"
      )
      (errorDetail \ "correlationId").as[String] shouldBe correlationId
    }
  }
}
