package controllers.base

import controllers.base.SearchVC.{childFilter, descendantFilter}
import controllers.generic.Search
import models.{Model, VirtualUnit}
import play.api.mvc.RequestHeader
import services.search.SearchConstants._


/**
 * Helpers for searching virtual collections
 */
trait SearchVC {
  this: Search =>

  /**
    * Filters for searching a virtual collection, depending on
    * whether or not there is a current query. If no query is
    * given the filters will fetch items at the child level only.
    * Otherwise they will return filters for items at all depths
    * in the virtual collection.
    */
  protected def vcSearchFilters(item: Model)(implicit request: RequestHeader): Map[String, Any] =
    if (!hasActiveQuery(request)) buildChildSearchFilter(item)
    else buildDescendentSearchFilter(item)

  protected def buildDescendentSearchFilter(item: Model): Map[String, Any] = item match {
    case v: VirtualUnit => Map((descendantFilter(v.id), ()))
    case d => Map(ANCESTOR_IDS -> d.id)
  }

  protected def buildChildSearchFilter(item: Model): Map[String, Any] = item match {
    case v: VirtualUnit => Map((childFilter(v.id), ()))
    case d => Map(PARENT_ID -> d.id)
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
