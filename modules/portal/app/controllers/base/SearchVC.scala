package controllers.base

import controllers.base.SearchVC.{childFilter, descendantFilter}
import controllers.generic.Search
import models.{Model, VirtualUnit}
import play.api.mvc.RequestHeader
import services.cypher.{CypherResult, CypherService}
import services.search.SearchConstants._

import scala.concurrent.Future
import scala.concurrent.Future.{successful => immediate}


/**
 * Helpers for searching virtual collections
 */
trait SearchVC {
  this: Search =>

  protected def cypher: CypherService

  /**
    * Filters for searching a virtual collection, depending on
    * whether or not there is a current query. If no query is
    * given the filters will fetch items at the child level only.
    * Otherwise they will return filters for items at all depths
    * in the virtual collection.
    */
  protected def vcSearchFilters(item: Model)(implicit request: RequestHeader): Future[Map[String,Any]] =
    if (!hasActiveQuery(request)) buildChildSearchFilter(item)
    else buildDescendentSearchFilter(item)

  /**
   * Fetch a list of descendant IDs for a given virtual collection
   * in order to constrain a search space. This is:
   *  - child virtual collections
   *  - top level documentary units
   *
   * @param id the parent VC id
   * @return a sequence of descendant IDs
   */
  protected def vcDescendantIds(id: String): Future[Seq[String]] = {

    def parseRows(res: CypherResult): Seq[String] = res.data.flatMap(_.flatMap(_.as[Seq[String]]))

    cypher.get(
      """
        |MATCH (vc:VirtualUnit {__id: {vcid}})
        |OPTIONAL MATCH (vc)<-[:isPartOf*]-(child)
        |OPTIONAL MATCH (ddoc)<-[:includesUnit]-(vc)
        |OPTIONAL MATCH (doc)<-[:includesUnit]-(child)
        |RETURN DISTINCT collect(DISTINCT child.__id) + collect(DISTINCT doc.__id) + collect(DISTINCT ddoc.__id)
      """.stripMargin, Map("vcid" -> play.api.libs.json.JsString(id))).map(parseRows).map(_.distinct)
  }

  /**
   * Fetch a list of descendant IDs for a given virtual collection
   * in order to constrain a search space. This is:
   *  - child virtual collections
   *  - top level documentary units
   *
   * @param item a documentary unit or virtual collection
   * @return a sequence of descendant IDs
   */
  protected def descendantIds(item: Model): Future[Seq[String]] = {
    item match {
      case v: VirtualUnit => vcDescendantIds(item.id)
      case d => Future.successful(Seq(item.id))
    }
  }

  protected def buildDescendentSearchFilter(item: Model): Future[Map[String, Any]] =
    item match {
      case v: VirtualUnit => immediate(Map((descendantFilter(v.id), ())))
      // otherwise, for documentary units, we can just query
      // all ancestors
      case d => immediate(Map((s"$ANCESTOR_IDS:${item.id}", ())))
    }

  protected def buildChildSearchFilter(item: Model): Future[Map[String,Any]] =
    immediate {
      item match {
        case v: VirtualUnit => Map((childFilter(v.id), ()))
        case d => Map((s"$PARENT_ID:${d.id}", ()))
      }
    }
}

object SearchVC {
  private def quote(value: String): String =
    "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

  // A join from the units included by the virtual units matching the query
  private def includedUnits(to: String, query: String): String =
    s"({!join from=$INCLUDED_UNIT_IDS to=$to v='${query.replace("\\", "\\\\").replace("'", "\\'")}'})"

  /**
    * A Solr filter for the immediate contents of a virtual collection:
    * its child collections and the units it includes.
    */
  def childFilter(id: String): String =
    s"$PARENT_ID:${quote(id)} OR ${includedUnits(ITEM_ID, s"$ITEM_ID:${quote(id)}")}"

  /**
    * A Solr filter for the contents of a virtual collection at any depth:
    * its descendant collections, the units they or it include, and the
    * descendants of those units.
    */
  def descendantFilter(id: String): String = {
    val collections = s"$ITEM_ID:${quote(id)} OR $ANCESTOR_IDS:${quote(id)}"
    s"$ANCESTOR_IDS:${quote(id)} OR ${includedUnits(ITEM_ID, collections)} OR ${includedUnits(ANCESTOR_IDS, collections)}"
  }
}
