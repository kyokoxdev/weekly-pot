package app.weeklypot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A currency: its ISO 4217 code, how many decimals its amounts have, and its English name.
 * Amounts are kept as whole numbers of the smallest part, so 12.50 USD is 1250 and 10,000 VND is 10000.
 */
final class Unit {
    /** Every national currency in use, the ones most likely to be wanted first. */
    private static final String[] TABLE = {
            "VND 0 Vietnamese Dong",
            "USD 2 US Dollar",
            "EUR 2 Euro",
            "JPY 0 Japanese Yen",
            "KRW 0 South Korean Won",
            "CNY 2 Chinese Yuan",
            "GBP 2 British Pound",
            "AUD 2 Australian Dollar",
            "CAD 2 Canadian Dollar",
            "SGD 2 Singapore Dollar",
            "THB 2 Thai Baht",
            "TWD 2 New Taiwan Dollar",
            "HKD 2 Hong Kong Dollar",
            "AED 2 United Arab Emirates Dirham",
            "AFN 2 Afghan Afghani",
            "ALL 2 Albanian Lek",
            "AMD 2 Armenian Dram",
            "AOA 2 Angolan Kwanza",
            "ARS 2 Argentine Peso",
            "AWG 2 Aruban Florin",
            "AZN 2 Azerbaijani Manat",
            "BAM 2 Bosnia-Herzegovina Convertible Mark",
            "BBD 2 Barbadian Dollar",
            "BDT 2 Bangladeshi Taka",
            "BHD 3 Bahraini Dinar",
            "BIF 0 Burundian Franc",
            "BMD 2 Bermudan Dollar",
            "BND 2 Brunei Dollar",
            "BOB 2 Bolivian Boliviano",
            "BRL 2 Brazilian Real",
            "BSD 2 Bahamian Dollar",
            "BTN 2 Bhutanese Ngultrum",
            "BWP 2 Botswanan Pula",
            "BYN 2 Belarusian Ruble",
            "BZD 2 Belize Dollar",
            "CDF 2 Congolese Franc",
            "CHF 2 Swiss Franc",
            "CLP 0 Chilean Peso",
            "COP 2 Colombian Peso",
            "CRC 2 Costa Rican Col\u00f3n",
            "CUP 2 Cuban Peso",
            "CVE 2 Cape Verdean Escudo",
            "CZK 2 Czech Koruna",
            "DJF 0 Djiboutian Franc",
            "DKK 2 Danish Krone",
            "DOP 2 Dominican Peso",
            "DZD 2 Algerian Dinar",
            "EGP 2 Egyptian Pound",
            "ERN 2 Eritrean Nakfa",
            "ETB 2 Ethiopian Birr",
            "FJD 2 Fijian Dollar",
            "FKP 2 Falkland Islands Pound",
            "GEL 2 Georgian Lari",
            "GHS 2 Ghanaian Cedi",
            "GIP 2 Gibraltar Pound",
            "GMD 2 Gambian Dalasi",
            "GNF 0 Guinean Franc",
            "GTQ 2 Guatemalan Quetzal",
            "GYD 2 Guyanaese Dollar",
            "HNL 2 Honduran Lempira",
            "HTG 2 Haitian Gourde",
            "HUF 2 Hungarian Forint",
            "IDR 2 Indonesian Rupiah",
            "ILS 2 Israeli New Shekel",
            "INR 2 Indian Rupee",
            "IQD 3 Iraqi Dinar",
            "IRR 2 Iranian Rial",
            "ISK 0 Icelandic Kr\u00f3na",
            "JMD 2 Jamaican Dollar",
            "JOD 3 Jordanian Dinar",
            "KES 2 Kenyan Shilling",
            "KGS 2 Kyrgystani Som",
            "KHR 2 Cambodian Riel",
            "KMF 0 Comorian Franc",
            "KPW 2 North Korean Won",
            "KWD 3 Kuwaiti Dinar",
            "KYD 2 Cayman Islands Dollar",
            "KZT 2 Kazakhstani Tenge",
            "LAK 2 Laotian Kip",
            "LBP 2 Lebanese Pound",
            "LKR 2 Sri Lankan Rupee",
            "LRD 2 Liberian Dollar",
            "LSL 2 Lesotho Loti",
            "LYD 3 Libyan Dinar",
            "MAD 2 Moroccan Dirham",
            "MDL 2 Moldovan Leu",
            "MGA 2 Malagasy Ariary",
            "MKD 2 Macedonian Denar",
            "MMK 2 Myanmar Kyat",
            "MNT 2 Mongolian Tugrik",
            "MOP 2 Macanese Pataca",
            "MRU 2 Mauritanian Ouguiya",
            "MUR 2 Mauritian Rupee",
            "MVR 2 Maldivian Rufiyaa",
            "MWK 2 Malawian Kwacha",
            "MXN 2 Mexican Peso",
            "MYR 2 Malaysian Ringgit",
            "MZN 2 Mozambican Metical",
            "NAD 2 Namibian Dollar",
            "NGN 2 Nigerian Naira",
            "NIO 2 Nicaraguan C\u00f3rdoba",
            "NOK 2 Norwegian Krone",
            "NPR 2 Nepalese Rupee",
            "NZD 2 New Zealand Dollar",
            "OMR 3 Omani Rial",
            "PAB 2 Panamanian Balboa",
            "PEN 2 Peruvian Sol",
            "PGK 2 Papua New Guinean Kina",
            "PHP 2 Philippine Peso",
            "PKR 2 Pakistani Rupee",
            "PLN 2 Polish Zloty",
            "PYG 0 Paraguayan Guarani",
            "QAR 2 Qatari Riyal",
            "RON 2 Romanian Leu",
            "RSD 2 Serbian Dinar",
            "RUB 2 Russian Ruble",
            "RWF 0 Rwandan Franc",
            "SAR 2 Saudi Riyal",
            "SBD 2 Solomon Islands Dollar",
            "SCR 2 Seychellois Rupee",
            "SDG 2 Sudanese Pound",
            "SEK 2 Swedish Krona",
            "SHP 2 St. Helena Pound",
            "SLE 2 Sierra Leonean Leone",
            "SOS 2 Somali Shilling",
            "SRD 2 Surinamese Dollar",
            "SSP 2 South Sudanese Pound",
            "STN 2 S\u00e3o Tom\u00e9 & Pr\u00edncipe Dobra",
            "SVC 2 Salvadoran Col\u00f3n",
            "SYP 2 Syrian Pound",
            "SZL 2 Swazi Lilangeni",
            "TJS 2 Tajikistani Somoni",
            "TMT 2 Turkmenistani Manat",
            "TND 3 Tunisian Dinar",
            "TOP 2 Tongan Pa\u02bbanga",
            "TRY 2 Turkish Lira",
            "TTD 2 Trinidad & Tobago Dollar",
            "TZS 2 Tanzanian Shilling",
            "UAH 2 Ukrainian Hryvnia",
            "UGX 0 Ugandan Shilling",
            "UYU 2 Uruguayan Peso",
            "UZS 2 Uzbekistani Som",
            "VES 2 Venezuelan Bol\u00edvar",
            "VUV 0 Vanuatu Vatu",
            "WST 2 Samoan Tala",
            "XAF 0 Central African CFA Franc",
            "XCD 2 East Caribbean Dollar",
            "XCG 2 Caribbean Guilder",
            "XOF 0 West African CFA Franc",
            "XPF 0 CFP Franc",
            "YER 2 Yemeni Rial",
            "ZAR 2 South African Rand",
            "ZMW 2 Zambian Kwacha",
            "ZWG 2 Zimbabwe Gold"
    };
    private static final Map<String, Unit> ALL = new LinkedHashMap<>();

    static {
        for (String row : TABLE) {
            ALL.put(row.substring(0, 3), new Unit(row.substring(0, 3), row.charAt(4) - '0', row.substring(6)));
        }
    }

    static final Unit VND = ALL.get("VND");
    static final Unit USD = ALL.get("USD");

    final String code;
    final int decimals;
    final String name;
    /** How many of the smallest part make one: 1, 100 or 1000. */
    final long parts;

    private Unit(String code, int decimals, String name) {
        this.code = code;
        this.decimals = decimals;
        this.name = name;
        long parts = 1;
        for (int i = 0; i < decimals; i++) parts *= 10;
        this.parts = parts;
    }

    static List<Unit> all() {
        return Collections.unmodifiableList(new ArrayList<>(ALL.values()));
    }

    /** The currency with this code, or null when there is none. */
    static Unit find(String code) {
        return ALL.get(code);
    }

    static Unit of(String code) {
        Unit unit = ALL.get(code);
        if (unit == null) throw new IllegalArgumentException("currency " + code);
        return unit;
    }

    /** What stands beside an amount. Only the dong has a sign here, since signs like $ fit many currencies. */
    String sign() {
        return this == VND ? "\u20AB" : code;
    }

    /** The largest amount that can be typed: ten billion. */
    long most() {
        return 10_000_000_000L * parts;
    }

    @Override
    public String toString() {
        return code + "  " + name;
    }
}
