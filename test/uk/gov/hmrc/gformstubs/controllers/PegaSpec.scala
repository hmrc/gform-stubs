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
import play.api.libs.json.{ JsObject, JsString }
import play.api.test.FakeRequest
import play.api.test.Helpers._

class PegaSpec extends AnyWordSpec with Matchers with GuiceOneAppPerSuite {

  implicit lazy val materializer: org.apache.pekko.stream.Materializer = app.materializer

  "createCase" should {
    "return 200 JSON for ServiceHub CreateCase" in {
      val fakeRequest = FakeRequest("POST", "/")
        .withHeaders("correlationid" -> "3cd60efe-3525-417d-bda2-2f148ecce693")
      val controller = new Pega(stubControllerComponents())
      val result = controller.createCase(fakeRequest)
      status(result) shouldBe Status.OK
      contentAsJson(result) shouldBe JsObject(
        Map(
          "ID"            -> JsString("HMRC-STUB-CASE-001"),
          "caseTypeID"    -> JsString("CreateCase"),
          "correlationId" -> JsString("3cd60efe-3525-417d-bda2-2f148ecce693")
        )
      )
    }
  }
}
