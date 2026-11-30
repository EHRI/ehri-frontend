package controllers.portal.base

import controllers.generic.{Read, Search}
import models.{Annotation, ContentType, UserProfile}
import services.search.SearchResult
import play.api.mvc._
import utils.Page

import scala.concurrent.Future


trait Related[MT] extends Read[MT] {
  this: PortalController with Search =>

  case class ItemRelatedRequest[A](
    item: MT,
    annotations: Page[Annotation],
    watched: Seq[String],
    userOpt: Option[UserProfile],
    request: Request[A]                                
  ) extends WrappedRequest[A](request)
    with WithOptionalUser
  
  def GetItemRelatedAction(id: String)(implicit ct: ContentType[MT]): ActionBuilder[ItemRelatedRequest, AnyContent] =
    ItemPermissionAction(id) andThen new CoreActionTransformer[ItemPermissionRequest, ItemRelatedRequest] {
      override protected def transform[A](request: ItemPermissionRequest[A]): Future[ItemRelatedRequest[A]] = {
        implicit val req: ItemPermissionRequest[A] = request
        val watchedF: Future[Seq[String]] = watchedItemIds(request.userOpt.map(_.id))
        val annotationF: Future[Page[Annotation]] = userDataApi.annotations[Annotation](id)
        for {
          watched <- watchedF
          annotations <- annotationF
        } yield ItemRelatedRequest(request.item, annotations, watched, request.userOpt, request)
      }
    }

  /**
    * Whether to show the related items section: if there are any,
    * or the user is searching or filtering them.
    */
  protected def hasRelated(result: SearchResult[_])(implicit request: RequestHeader): Boolean =
    result.page.total > 0 || hasActiveQuery(request) || result.facets.exists(_.values.nonEmpty)
}
