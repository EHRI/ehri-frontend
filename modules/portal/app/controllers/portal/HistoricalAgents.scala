package controllers.portal

import controllers.AppComponents
import controllers.generic.Search
import controllers.portal.base.{Generic, PortalController, Related}

import javax.inject.{Inject, Singleton}
import models.{EntityType, HistoricalAgent, Model}
import play.api.mvc.{Action, AnyContent, ControllerComponents}
import services.search.{SearchParams, SearchSort}
import utils.PageParams


@Singleton
case class HistoricalAgents @Inject()(
  controllerComponents: ControllerComponents,
  appComponents: AppComponents,
  fc: FacetConfig
)
  extends PortalController
  with Generic[HistoricalAgent]
  with Related[HistoricalAgent]
  with Search {

  private val portalAgentRoutes = controllers.portal.routes.HistoricalAgents

  def searchAll(params: SearchParams, paging: PageParams): Action[AnyContent] = UserBrowseAction.async { implicit request =>
    findType[HistoricalAgent](params = params, paging = paging, facetBuilder = fc.historicalAgentFacets).map { result =>
      Ok(views.html.historicalAgent.list(result,
        portalAgentRoutes.searchAll(), request.watched))
    }
  }

  def browse(id: String, params: SearchParams, paging: PageParams): Action[AnyContent] = GetItemRelatedAction(id).async { implicit request =>
    find[Model](params, paging, relatedTo = Some(id), sort = SearchSort.Name, facetBuilder = fc.relatedSearchFacets).map { result =>
      Ok(views.html.historicalAgent.show(request.item, request.annotations, result,
        portalAgentRoutes.browse(id), request.watched, hasRelated(result)))
    }
  }

  def render(id: String, format: Option[String], asFile: Boolean): Action[AnyContent] = OptionalUserAction.async { implicit request =>
    renderItem(EntityType.HistoricalAgent, id, format, Seq("eac"), asFile)
  }
}
