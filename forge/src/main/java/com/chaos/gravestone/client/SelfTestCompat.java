package com.chaos.gravestone.client;

import com.swacky.ohmega.api.AccessoryHelper;
import com.swacky.ohmega.api.IAccessory;

/** Ohmega solo admite objetos registrados como accesorio: registra el de la autoprueba. Se carga solo si está. */
public final class SelfTestCompat {

	private SelfTestCompat() {}

	public static void bindOhmega() {
		AccessoryHelper.bindAccessory(RegressionTest.ohmegaItem, new IAccessory() {});
	}
}
