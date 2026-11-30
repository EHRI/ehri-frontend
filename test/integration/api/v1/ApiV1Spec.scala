package integration.api.v1

import controllers.api.v1.ApiV1
import helpers.IntegrationTestRunner
import models.EntityType
import models.api.v1.JsonApiV1
import org.everit.json.schema.ValidationException
import org.everit.json.schema.loader.SchemaLoader
import org.json.{JSONObject, JSONTokener}
import play.api.http.{ContentTypes, HeaderNames}
import play.api.libs.json._
import play.api.test.FakeRequest
import services.data.Constants.DEFAULT_LIST_LIMIT
import services.search.{SearchConstants, SearchParams}
import utils.{FieldFilter, PageParams}


class ApiV1Spec extends IntegrationTestRunner {
  import mockdata.privilegedUser
  private val apiRoutes = controllers.api.v1.routes.ApiV1
  private val docRoutes = controllers.units.routes.DocumentaryUnits

  private def validateJson(json: JsValue): Unit = {
    val is = getClass.getResourceAsStream("/jsonapi-schema.json")
    try {
      val rawSchema = new JSONObject(new JSONTokener(is))
      val schema = SchemaLoader.load(rawSchema)
      schema.validate(new JSONObject(Json.prettyPrint(json)))
    } catch {
      case se: ValidationException =>
        println(se.getMessage)
        import scala.jdk.CollectionConverters._
        se.getCausingExceptions.asScala.foreach { e =>
          println(" - " + e.getMessage)
        }
        throw se
    } finally {
      is.close()
    }
  }

  "API/V1" should {
    "say forbodden when authorization enabled" in new ITestApp(
      Map(
        "ehri.api.v1.authorization.enabled" -> true,
        "ehri.api.v1.authorization.tokens" -> List("allowed")
      )
    ) {
      val idx1 = FakeRequest(apiRoutes.search())
        .withHeaders(ACCEPT -> ContentTypes.JSON).call()
      status(idx1) must_== FORBIDDEN
      contentAsJson(idx1) \ "errors" \ 0 \ "detail" must_== JsDefined(JsString("Token required"))

      val idx2 = FakeRequest(apiRoutes.search())
        .withHeaders(HeaderNames.AUTHORIZATION -> "Bearer allowed")
        .call()
      status(idx2) must_== OK
    }

    "give Not Acceptable with a modified Accept header" in new ITestApp {
      val idx = FakeRequest(apiRoutes.search())
        .withHeaders(HeaderNames.ACCEPT -> (JsonApiV1.JSONAPI_MIMETYPE + ";encoding=utf8"))
        .call()
      status(idx) must_== NOT_ACCEPTABLE
    }

    "not allow unlimited searches" in new ITestApp {
      val search = FakeRequest(apiRoutes.search(paging = PageParams(limit = -1))).call()
      status(search) must_== OK
      val total = (contentAsJson(search) \ "meta" \ "total").as[Int]
      (contentAsJson(search) \ "meta" \ "pages").as[Int] must_== (total + DEFAULT_LIST_LIMIT - 1) / DEFAULT_LIST_LIMIT
    }

    "allow fetching items" in new ITestApp {
      val fetch = FakeRequest(apiRoutes.fetch("c4")).call()
      status(fetch) must_== OK
      validateJson(contentAsJson(fetch))
      contentAsJson(fetch) \ "data" \ "attributes" \ "descriptions" \ 0 \
        "scopeAndContent" must_== JsDefined(JsString("Some description text for c4"))
    }

    "allow fetching items by PID" in new ITestApp(
        specificConfig = Map("ehri.portal.arks.display" -> true)) {
      val fetch = FakeRequest(apiRoutes.fetch("c4-12345678", pid = true)).call()
      status(fetch) must_== OK
      validateJson(contentAsJson(fetch))
      contentAsJson(fetch) \ "data" \ "meta" \ "pid" must_== JsDefined(JsString("c4-12345678"))
    }

    "allow fetching items by prefixed PID" in new ITestApp(
        specificConfig = Map("ehri.portal.arks.display" -> true, "ehri.portal.arks.urlPrefix" -> "https://arks.org/ark:12345/x1")) {
      val fetch = FakeRequest(apiRoutes.fetchArk("ark:12345/p0c4-12345678")).call()
      status(fetch) must_== OK
      validateJson(contentAsJson(fetch))
      contentAsJson(fetch) \ "data" \ "meta" \ "pid" must_== JsDefined(JsString("c4-12345678"))
      contentAsJson(fetch) \ "data" \ "meta" \ "ark" must_== JsDefined(JsString("https://arks.org/ark:12345/x1c4-12345678"))
    }

    "forbid fetching protected items" in new ITestApp {
      val fetch = FakeRequest(apiRoutes.fetch("c1")).call()
      status(fetch) must_== NOT_FOUND
      validateJson(contentAsJson(fetch))
    }

    "return GONE for removed items" in new ITestApp {
      val delete = FakeRequest(docRoutes.deletePost("c4"))
        .withUser(privilegedUser)
        .call()
      status(delete) must_== SEE_OTHER

      val gone = FakeRequest(apiRoutes.fetch("c4")).call()
      status(gone) must_== GONE
      validateJson(contentAsJson(gone))
      contentAsJson(gone) \ "errors" \ 0 \ "title" must_== JsDefined(JsString("Gone"))

      val gonePid = FakeRequest(apiRoutes.fetch("c4-12345678", pid = true)).call()
      status(gonePid) must_== GONE
      validateJson(contentAsJson(gone))
    }

    "send CORS headers" in new ITestApp {
      // `/api` is configured as a prefix in play.filters.cors.pathPrefixes
      val testOrigin = "http://example.com"
      val testHost = "localhost"

      val api = FakeRequest(apiRoutes.search())
        .withHeaders(HeaderNames.HOST -> testHost, HeaderNames.ORIGIN -> testOrigin)
        .call()
      header(HeaderNames.ACCESS_CONTROL_ALLOW_ORIGIN, api) must beSome("*")

      val nonApi = FakeRequest(GET, "/")
        .withHeaders(HeaderNames.HOST -> testHost, HeaderNames.ORIGIN -> testOrigin)
        .call()
      header(HeaderNames.ACCESS_CONTROL_ALLOW_ORIGIN, nonApi) must beNone
    }

    "contain the right metadata" in new ITestApp {
      val fetch = FakeRequest(apiRoutes.fetch("r1")).call()
      status(fetch) must_== OK
      validateJson(contentAsJson(fetch))
      contentAsJson(fetch) \ "data" \ "meta" \ "subitems" must_== JsDefined(JsNumber(3))
    }

    "contain the right attributes with sparse fieldsets" in new ITestApp {
      val fetch = FakeRequest(apiRoutes.fetch("r1",
        fields = Seq(FieldFilter(EntityType.Repository, Seq("name"))))).call()
      status(fetch) must_== OK
      validateJson(contentAsJson(fetch))
      val attrs = (contentAsJson(fetch) \ "data" \ "attributes")
        .asOpt[JsObject].map(_.value) must beSome.which { obj =>
        obj must haveKey("name")
        obj must not(haveKey("otherFormsOfName"))
      }
    }

    "allow searching all items" in new ITestApp {
      val search = FakeRequest(apiRoutes.search()).call()
      status(search) must_== OK
      validateJson(contentAsJson(search))
    }

    "allow searching in items" in new ITestApp {
      val search = FakeRequest(apiRoutes.searchIn("r1")).call()
      status(search) must_== OK
      validateJson(contentAsJson(search))
    }

    "search all levels of virtual collections with a query" in new ITestApp {
      val search = FakeRequest(GET, apiRoutes.searchIn("vc1").url + "?q=test").call()
      status(search) must_== OK
      searchParamBuffer.last.filters.headOption must beSome.which { case (k, _) =>
        k must contain(SearchConstants.ANCESTOR_IDS)
      }
    }

    "allow searching related items" in new ITestApp {
      val search = FakeRequest(apiRoutes.related("c4")).call()
      status(search) must_== OK
      validateJson(contentAsJson(search))
      contentAsJson(search) \ "data" \ 0 \ "id" must_== JsDefined(JsString("r4"))
    }

    "include context when search in items" in new ITestApp {
      val search = FakeRequest(GET, apiRoutes.searchIn("r1").url + "?limit=1&page=2").call()
      status(search) must_== OK
      validateJson(contentAsJson(search))
      contentAsJson(search) \ "included" \ 0 \ "id" must_== JsDefined(JsString("r1"))
    }

    "include facet metadata when facet param is given" in new ITestApp {
      val search = FakeRequest(apiRoutes.search(params = SearchParams(facets = Seq("lang")))).call()
      status(search) must_== OK
      validateJson(contentAsJson(search))
      contentAsJson(search) \ "meta" \ "facets" \ 0 \ "param" must_== JsDefined(JsString("lang"))
    }

    "remove the ARK prefix correctly" in {
      "ark:12345/x1" must beMatching(ApiV1.arkPattern)
      "ark:/12345/x1" must beMatching(ApiV1.arkPattern)
      "ark:12345/x1abc" must not(beMatching(ApiV1.arkPattern))
    }
  }
}
