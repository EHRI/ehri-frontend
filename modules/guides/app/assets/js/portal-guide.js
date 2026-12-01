jQuery(function($) {
  var routes = jsRoutes.controllers.portal.guides;

  var hideOthers = function(elem) {
    $(".popover-accesspoints").not(elem).filter(function() {
      return $(this).data("loaded");
    }).popover("hide");
  };

  // Show a popover listing (up to five) documents linked to an access point
  // within the guide, with a link to browse the rest
  $(document).on("click", ".popover-accesspoints", function(event) {
    event.preventDefault();
    var $elem = $(this),
        id = $elem.data("target"),
        count = parseInt($elem.data("count"), 10) || 0;

    if ($elem.data("loaded")) {
      hideOthers(this);
      return;
    }
    $elem.data("loaded", true).css("cursor", "wait");

    $.get(routes.Guides.linkedDataInContext(id, VIRTUAL_UNIT).url, function(data) {
      $elem.css("cursor", "pointer");
      if (data.length === 0) {
        $elem.hide();
        return;
      }
      var $list = $("<ul>", {"class": "list-unstyled"});
      $.each(data, function(i, link) {
        $list.append($("<li>").append($("<a>")
            .attr("href", routes.DocumentaryUnits.browse(GUIDE_PATH, link.id).url)
            .text(link.name)));
      });
      if (count > data.length) {
        $list.append($("<li>").append($("<a>")
            .attr("href", VIRTUAL_UNIT_ROUTE + encodeURIComponent(id))
            .text((count - data.length) + " more...")));
      }
      $elem.popover({
        content: $("<small>").append($list)[0].outerHTML,
        html: true,
        trigger: "click",
        container: "body"
      }).popover("show");
      hideOthers($elem[0]);
    });
  });
});
