package com.bnbiswas.fieldsalesapp.navigation

object Routes {
    const val SPLASH = "splash"
    const val LOGIN = "login"
    const val REP_HOME = "rep_home"
    const val SHOP_LIST = "shop_list"
    const val SHOP_DETAIL = "shop_detail/{shopId}"
    const val CHECK_IN = "check_in/{shopId}"
    const val ORDER = "order/{shopId}/{checkInId}"
    const val EDIT_ORDER = "edit_order/{orderId}"
    const val HISTORY = "history"
    const val SYNC_STATUS = "sync_status"
    const val SETTINGS = "settings"

    const val MANAGER_HOME = "manager_home"
    const val REP_DETAIL = "rep_detail/{repId}/{repName}/{visitDate}"
    const val VISIT_DETAIL = "visit_detail/{checkInId}"
    const val ORDER_DETAIL = "order_detail/{orderId}"

    fun shopDetail(shopId: String) = "shop_detail/$shopId"
    fun checkIn(shopId: String) = "check_in/$shopId"
    fun order(shopId: String, checkInId: String) = "order/$shopId/$checkInId"
    fun editOrder(orderId: String) = "edit_order/$orderId"
    fun repDetail(repId: String, repName: String, visitDate: String): String =
        "rep_detail/$repId/${java.net.URLEncoder.encode(repName, "UTF-8")}/$visitDate"
    fun visitDetail(checkInId: String) = "visit_detail/$checkInId"
    fun orderDetail(orderId: String) = "order_detail/$orderId"
}
