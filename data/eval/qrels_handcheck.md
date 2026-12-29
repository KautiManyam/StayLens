# Relevance judgments: hand-check sheet

A seeded 20% sample of `qrels.json`, graded by the primary judge (gpt-5.4-mini) and independently by a
second judge (gpt-5.5). Fill the **Human** column with 0/1/2 after reading the listing's reviews,
then the agreement rate between you and the judges can be computed.

| # | Query | Listing | Primary | Second | Human | Primary's reason |
|---|---|---|---|---|---|---|
| 1 | historic Montford neighborhood | 23150406 | 2 | 2 |   | The listing is explicitly in Historic Montford, and multiple reviews confirm it is a historic Montford neighborhood home close to downtown. |
| 2 | easy self check-in with a keypad | 4108784 | 2 | 1 |   | Multiple guests describe the stay as easy to get into, easy check-in, and easy to access, which strongly supports self check-in convenience. |
| 3 | short drive to the Biltmore Estate | 14934441 | 2 | 2 |   | The listing explicitly says it is 2.5 miles to the Biltmore Estate main gate, and multiple reviews confirm it’s close to the Biltmore. |
| 4 | quiet for remote work | 31493518 | 2 | 2 |   | Guests repeatedly describe the cottage as quiet, peaceful, and suitable for work stays, including overnight shift and work-week stays. |
| 5 | near the Grove Park Inn | 43557709 | 1 | 0 |   | The listing is near downtown Asheville and the Blue Ridge Parkway, but there is no explicit evidence that it is near the Grove Park Inn. |
| 6 | accessible, no stairs, single level | 15009504 | 0 | 0 |   | Reviews say the apartment requires a stairway/stone staircase and is not recommended for mobility issues. |
| 7 | short drive to the Biltmore Estate | 20146236 | 1 | 1 |   | Reviews show it is a convenient short drive to Asheville areas, but there is no explicit evidence that it is a short drive to Biltmore Estate specifically. |
| 8 | close to the Asheville airport | 7665386 | 0 | 0 |   | The listing is in West Asheville, but there is no evidence it is close to the Asheville airport. |
| 9 | secluded cabin in the woods | 16977918 | 2 | 2 |   | The listing and reviews explicitly describe a peaceful, secluded cabin in the woods with a remote feel. |
| 10 | comfortable bed and great sleep | 31493518 | 2 | 2 |   | Reviews explicitly describe the bed as super comfortable and the stay as quiet, peaceful, and very comfortable, supporting great sleep. |
| 11 | blackout curtains | 7947839 | 1 | 2 |   | The listing has room-darkening shades, which may help, but blackout curtains are not explicitly mentioned. |
| 12 | fireplace for a winter weekend | 39849897 | 2 | 2 |   | The listing explicitly has an indoor gas fireplace, which fits a winter weekend stay. |
| 13 | historic Montford neighborhood | 2296152 | 2 | 2 |   | The listing explicitly says it is in the Montford neighborhood, and multiple reviews confirm the historic Montford area. |
| 14 | secluded cabin in the woods | 38101783 | 2 | 2 |   | The listing and reviews explicitly describe it as a quiet, private cabin in the woods/forest with trees and nature around it. |
| 15 | walk to the River Arts District | 22984192 | 2 | 2 |   | The listing explicitly says it is a short walk to the River Arts District, and multiple reviews confirm the district is walkable. |
| 16 | short drive to the Biltmore Estate | 20131746 | 2 | 2 |   | The listing explicitly says the Biltmore Estate is 2.5 miles away, and multiple guests confirm it’s a short drive or about 10 minutes away. |
| 17 | near the Grove Park Inn | 34095689 | 2 | 2 |   | A guest specifically says it was a short Uber drive to the Grove Park Inn, directly supporting the location need. |
| 18 | beautiful garden to relax in | 21013638 | 2 | 2 |   | Reviews repeatedly confirm beautiful gardens/flowers and relaxing outdoor spaces at the cottage. |
| 19 | fast wifi | 29902436 | 2 | 2 |   | A guest explicitly says the WiFi was fast and suitable for Zoom calls. |
| 20 | great for a couples' getaway | 18151750 | 2 | 2 |   | Guests repeatedly describe it as perfect/cozy for a couple or two people, with a romantic, quiet setting and convenient location. |
| 21 | secluded cabin in the woods | 15158878 | 1 | 2 |   | Guests describe it as secluded and rustic with woods/nature nearby, but it is a historic estate cottage close to downtown rather than a true isolated cabin in the woods. |
| 22 | great value for the price | 36573403 | 2 | 2 |   | Multiple reviews explicitly call it a good value, great deal, or nice place for the price. |
| 23 | romantic anniversary trip | 29798879 | 2 | 2 |   | Guests explicitly mention staying here for an anniversary trip, and reviews describe it as a perfect, comfortable couple’s getaway. |
| 24 | is the road up to the house okay for a regular car in winter | 36958278 | 1 | 0 |   | There is evidence the driveway is steep and challenging, but no clear information about winter conditions for a regular car. |
| 25 | a place where I can take video calls all day without the connection dropping | 31902908 | 1 | 1 |   | The listing has Wi‑Fi and a dedicated workspace, but there’s no explicit evidence that the connection is stable enough for video calls all day. |
| 26 | quiet for remote work | 36241169 | 2 | 1 |   | Multiple guests describe the space as quiet and suitable for remote work, including one who worked remotely there and others who found it quiet and comfortable. |
| 27 | spotless, the cleanest Airbnb we have stayed in | 31411568 | 2 | 2 |   | Multiple reviews explicitly call the cottage spotless, pristine, impeccably clean, and the cleanest Airbnb they’ve stayed in. |
| 28 | host left a thoughtful welcome basket and local recommendations | 23558686 | 2 | 2 |   | Reviews explicitly mention snacks, treats, bottled water, personalized notes, and local recommendations. |
| 29 | porch with rocking chairs to drink coffee in the morning | 39487580 | 2 | 1 |   | Reviews mention swing/hammock chairs on the porch for morning coffee, matching the query closely. |
| 30 | close to the Asheville airport | 38413800 | 1 | 0 |   | The listing is close to downtown and Biltmore, but there is no evidence it is close to the Asheville airport. |
| 31 | tiny house | 49232318 | 2 | 2 |   | The listing explicitly says it is a tiny house, and multiple reviews confirm the tiny home/tiny house experience. |
| 32 | close to Black Mountain and Weaverville | 34791824 | 0 | 0 |   | The listing and reviews only support closeness to Asheville/downtown, not Black Mountain or Weaverville. |
| 33 | washer and dryer | 32607516 | 2 | 2 |   | The listing explicitly includes a dryer and guests confirm access to washer and dryer. |
| 34 | air conditioning kept it cool in the summer | 2326086 | 1 | 1 |   | Guests say the loft stayed comfortable during summer heat, but there is no explicit evidence of air conditioning. |
| 35 | romantic anniversary trip | 17310280 | 2 | 2 |   | Reviews confirm it was used for anniversary getaways and a romantic two-person stay, with private scenic views and a cozy secluded setting. |
| 36 | near hiking trails and waterfalls | 12848084 | 2 | 2 |   | The listing explicitly says it is close to hiking and waterfalls, and guests confirm easy access to hikes and waterfall visits. |
| 37 | creek running by the cabin | 4994407 | 0 | 0 |   | The listing and reviews mention mountain views and a quiet setting, but give no evidence of a creek running by the cabin. |
| 38 | pack n play and high chair for a baby | 18375617 | 2 | 1 |   | The listing explicitly offers a Pack ’n play/Travel crib, and a review says the hosts provided a pack and play for a baby, but there is no evidence of a high chair. |
| 39 | quiet for remote work | 15371871 | 2 | 2 |   | Reviews repeatedly describe the cottage as quiet and peaceful, including one noting it works well for getting work done. |
| 40 | near hiking trails and waterfalls | 3084395 | 1 | 1 |   | The listing is near the Blue Ridge Parkway and guests mention hiking, but there is no explicit evidence of nearby hiking trails or waterfalls. |
| 41 | great for a couples' getaway | 642676199912839483 | 2 | 2 |   | Guests explicitly describe it as great for a getaway with a significant other and for an anniversary/couple trip. |
| 42 | walkable to downtown breweries | 46277556 | 2 | 2 |   | The listing is downtown and multiple reviews confirm it is very walkable to breweries, including downtown and south slope breweries. |
| 43 | farm stay with chickens and fresh eggs | 24916446 | 0 | 0 |   | The listing describes a garden-level home in a neighborhood, but there is no evidence of chickens, fresh eggs, or an actual farm stay. |
| 44 | washer and dryer | 51706509 | 2 | 2 |   | The listing explicitly includes a washer and a free in-unit dryer, and guests describe it as well equipped. |
| 45 | safe neighborhood for a solo female traveler | 13582513 | 2 | 2 |   | Reviews describe the area as lovely, safe, and comfortable for solo female/solo travelers, with private access and no issues. |
| 46 | walk to the River Arts District | 33217597 | 2 | 2 |   | The listing is in the heart of the River Arts District, and multiple reviews confirm it’s walkable to the RAD. |
| 47 | you can hear the upstairs neighbors walking around | 46277556 | 2 | 2 |   | A review explicitly says there is an upstairs rental and you can hear footsteps when people walk around. |
| 48 | close to the Asheville airport | 36958278 | 0 | 0 |   | The listing is close to downtown Asheville, but it provides no evidence that it is close to the Asheville airport. |
| 49 | great for a couples' getaway | 38101783 | 2 | 2 |   | Reviews explicitly call it perfect for a couple’s getaway and mention comfortable space for two, a quiet cabin, and a relaxing hot tub. |
| 50 | hot tub | 43349933 | 2 | 2 |   | The listing explicitly advertises a hot tub, and multiple guests confirm it was clean, hot, and enjoyed. |
| 51 | close to Black Mountain and Weaverville | 38597290 | 2 | 1 |   | Reviews say it’s about 20–25 minutes from Black Mountain and close to Asheville, which supports the location need. |
| 52 | is the road up to the house okay for a regular car in winter | 47330330 | 0 | 0 |   | No listing or review evidence says the road is winter-safe for a regular car. |
| 53 | walk to the River Arts District | 33362049 | 2 | 2 |   | Reviews repeatedly confirm the place is within walking distance to the River Arts District. |
| 54 | somewhere I won't hear traffic at night | 2411109 | 1 | 2 |   | The room is described as in a quiet neighborhood and several guests mention it was quiet, but one review says you can hear noises and TV from other rooms, so nighttime traffic avoidance isn’t clearly guaranteed. |
| 55 | we brought our pup and the host made him feel welcome | 21947972 | 2 | 2 |   | Guests repeatedly say the host was welcoming and the stay made their dogs feel very welcome and cared for. |
| 56 | somewhere I won't hear traffic at night | 29491343 | 2 | 2 |   | Guests repeatedly describe the home as very quiet and peaceful at night, with no traffic noise. |
| 57 | clean and cozy cabin | 24817711 | 2 | 1 |   | Guests repeatedly describe the cabin as clean and cozy, with a comfortable, well-kept space. |
| 58 | easy self check-in with a keypad | 20663042 | 2 | 1 |   | The listing explicitly offers self check-in with a lockbox, and multiple guests describe the check-in as easy and frictionless. |
| 59 | nice place to unwind after a long day of hiking | 3084395 | 2 | 2 |   | Guests repeatedly describe it as peaceful, quiet, comfortable, and relaxing with great views and outdoor fire features, making it a good place to unwind after hiking. |
| 60 | accessible, no stairs, single level | 20504787 | 0 | 0 |   | The listing explicitly says you must climb one flight of stairs, so it is not single-level or stair-free. |
| 61 | pack n play and high chair for a baby | 24396068 | 2 | 2 |   | The listing explicitly includes both a high chair and a pack ’n play/travel crib, and multiple reviews confirm these toddler amenities. |
| 62 | thin walls | 3868910 | 1 | 0 |   | The listing is described as a basement apartment, but there’s no evidence that it has thin walls or notable noise transfer. |
| 63 | close to the Blue Ridge Parkway | 6724476 | 2 | 2 |   | The listing explicitly says it is 5 minutes to the Blue Ridge Parkway, and multiple reviews confirm it is very close to the Parkway. |
| 64 | close to Black Mountain and Weaverville | 17649947 | 1 | 0 |   | The listing is in Asheville and reviewers say it is close to West Asheville and downtown, but there is no evidence it is close to Black Mountain or Weaverville specifically. |
| 65 | short drive to the Biltmore Estate | 16003488 | 2 | 2 |   | A review explicitly says it is about a 10 minute drive to the Biltmore Estate. |
| 66 | porch with rocking chairs to drink coffee in the morning | 840696 | 2 | 1 |   | Guests repeatedly mention a porch/deck and specifically enjoying morning coffee there, matching the query well. |
| 67 | short drive to the Biltmore Estate | 26753930 | 2 | 2 |   | The listing explicitly says Biltmore Estate is about a 10-minute drive, and multiple reviews confirm it’s convenient for Biltmore. |
| 68 | clean and cozy cabin | 46562220 | 2 | 2 |   | Reviews repeatedly describe the cabin as very clean and cozy. |
| 69 | fast wifi | 36972360 | 2 | 2 |   | The listing explicitly offers fast wifi at 246 Mbps, and reviews confirm it worked well for remote work. |
| 70 | accessible, no stairs, single level | 32424479 | 2 | 1 |   | The listing explicitly says it is a single level home, and reviews mention easy access and parking right by the entrance, which supports accessibility with no stairs. |
| 71 | great value for the price | 1332684 | 2 | 2 |   | Guests explicitly call it great value for the price and mention the space and location make it worth it. |
| 72 | well stocked kitchen for cooking meals | 16977918 | 2 | 2 |   | Multiple reviews explicitly say the kitchen is well stocked and well equipped for cooking meals. |
| 73 | beautiful garden to relax in | 38101783 | 1 | 1 |   | The listing shows a wooded, relaxing cabin with hot tub and trees, but there is no evidence of a beautiful garden specifically. |
| 74 | EV charger | 38796139 | 0 | 0 |   | No EV charger is mentioned in the listing description, amenities, or reviews. |
| 75 | accessible, no stairs, single level | 20855873 | 1 | 0 |   | Reviews say it’s accessible and has fewer steps, but there’s no clear evidence it is fully single-level or stair-free. |
| 76 | great for a couples' getaway | 20454654 | 2 | 2 |   | Guests repeatedly describe it as a quiet, private, cozy stay that works well for two people, making it a strong couples' getaway option. |
| 77 | tubing on the French Broad River | 29026930 | 1 | 1 |   | The listing is near the French Broad River and guests mention nearby river trails, but there is no evidence it specifically offers tubing access or arrangements. |
| 78 | well stocked kitchen for cooking meals | 25518066 | 2 | 2 |   | Reviews repeatedly describe a well-stocked, well-appointed kitchen with plenty to cook with and all needed dishes. |
| 79 | great value for the price | 21693285 | 2 | 2 |   | Multiple reviews say the price was great and you cannot beat the price for what you get. |
| 80 | walk to the River Arts District | 50304584 | 2 | 2 |   | Multiple reviews and the description explicitly say it is walkable to or in the River Arts District. |
| 81 | porch with rocking chairs to drink coffee in the morning | 39811858 | 2 | 1 |   | Reviews explicitly mention a porch perfect for morning coffee and porch seating with nice furniture. |
| 82 | historic Montford neighborhood | 21437451 | 2 | 2 |   | The listing explicitly says it is in Asheville’s Historic Montford neighborhood, and multiple reviews confirm it is near historic Montford. |
| 83 | fast wifi | 32851430 | 2 | 2 |   | A guest explicitly said the WiFi was very good, and the listing also includes Wifi and Ethernet connection. |
| 84 | spotless, the cleanest Airbnb we have stayed in | 24098735 | 2 | 2 |   | Multiple reviews explicitly call the apartment spotless and the cleanest/very clean, strongly matching the cleanliness-focused query. |
| 85 | well stocked kitchen for cooking meals | 31693217 | 2 | 2 |   | Multiple reviews explicitly say the kitchen is well stocked, well-equipped, or amazing, and the listing also includes full kitchen essentials and appliances. |
| 86 | near hiking trails and waterfalls | 4448604 | 2 | 1 |   | The listing explicitly says hiking trails are right out the door, and reviews mention nearby trails and hiking, supporting the location need. |
| 87 | a place where I can take video calls all day without the connection dropping | 32851430 | 2 | 1 |   | Guests explicitly say the WiFi was very good and the place was perfect for work, supporting reliable video calls all day. |
| 88 | historic Montford neighborhood | 32819433 | 2 | 2 |   | Reviews explicitly say the listing is in or walking through the Montford neighborhood, with historic homes and walkable access to downtown. |
| 89 | comfortable bed and great sleep | 2411109 | 2 | 2 |   | Multiple reviews explicitly say the bed was comfortable and the stay provided an excellent night’s sleep. |
| 90 | washer and dryer | 721993461963622015 | 2 | 2 |   | The listing explicitly offers an in-unit washer and dryer, and multiple reviews confirm they were available. |
| 91 | peaceful retreat but only minutes from town | 19101996 | 2 | 2 |   | Reviews confirm a quiet, peaceful retreat that is also close to downtown/town and within minutes of city attractions. |
| 92 | a place where I can take video calls all day without the connection dropping | 15685101 | 1 | 1 |   | The listing advertises wifi and a dedicated workspace, but there’s no explicit evidence it supports stable all-day video calls without drops. |
| 93 | walk to the River Arts District | 20208429 | 2 | 2 |   | Multiple reviews explicitly say it is walkable to and within easy walking distance of the River Arts District. |
| 94 | walkable to downtown breweries | 14168464 | 2 | 2 |   | The listing is downtown and reviews repeatedly confirm it is walkable to South Slope breweries and other downtown breweries. |
| 95 | hot tub with mountain views | 26276337 | 2 | 2 |   | The listing explicitly offers a private hot tub and mountain views, and multiple reviews confirm enjoying the mountain view from the hot tub. |
| 96 | tiny house | 25418819 | 2 | 2 |   | The listing and reviews explicitly describe it as a tiny house/tiny home, directly matching the query. |
| 97 | farm stay with chickens and fresh eggs | 24280176 | 0 | 0 |   | The listing is a private basement apartment near Asheville, with no evidence of chickens, eggs, or a farm stay. |
| 98 | close to the Blue Ridge Parkway | 31241544 | 2 | 2 |   | The listing explicitly says the Blue Ridge Parkway is about two miles away, and multiple reviews confirm easy access to it. |
| 99 | well stocked kitchen for cooking meals | 20016326 | 2 | 2 |   | Reviews repeatedly say the kitchen is well stocked and that guests cooked meals there easily. |
| 100 | blackout curtains | 6724476 | 0 | 0 |   | Reviews explicitly say the rooms had no curtains, so blackout curtains are not supported. |
| 101 | free parking | 46901035 | 2 | 2 |   | The listing explicitly says it includes complimentary parking and free parking on premises, and multiple guests confirm the parking space. |
| 102 | creek running by the cabin | 32415241 | 0 | 0 |   | No listing facts or reviews mention a creek running by or near the cabin. |
| 103 | host left a thoughtful welcome basket and local recommendations | 29204619 | 2 | 2 |   | Reviews explicitly mention thoughtful welcome treats like muffins, bread, brownies, and local recommendations. |
| 104 | dog friendly | 29073142 | 2 | 2 |   | The listing explicitly says dog friendly and pets allowed, and multiple reviews confirm it works well for dogs. |
| 105 | close to the Asheville airport | 7418991 | 0 | 0 |   | The listing is in downtown Asheville, but there is no evidence it is close to the Asheville airport. |
| 106 | bachelorette weekend with a big group | 22517744 | 1 | 0 |   | It suits a small weekend getaway, but the listing is for only 4 guests and does not support a big group or bachelorette party. |
| 107 | EV charger | 38849359 | 2 | 2 |   | Multiple guest reviews explicitly mention a working EV/L2 charger. |
| 108 | safe neighborhood for a solo female traveler | 8443279 | 1 | 2 |   | Guests describe the area as quiet, safe, and friendly, but there is no explicit evidence specifically addressing safety for a solo female traveler. |
| 109 | West Asheville walkable to restaurants and bars | 23874576 | 2 | 2 |   | The listing explicitly says it’s one block off Haywood Road and walkable to restaurants, pubs, and bars, and multiple reviews confirm this. |
| 110 | we brought our pup and the host made him feel welcome | 27931927 | 2 | 2 |   | Guests repeatedly say they brought dogs and that the host was kind, accommodating, and made them feel welcome. |
| 111 | close to the Asheville airport | 32851430 | 0 | 0 |   | The listing is described as close to downtown Asheville, but there is no evidence it is close to the Asheville airport. |
| 112 | hot tub with mountain views | 23516374 | 1 | 2 |   | The listing has a hot tub and mountain view, but the views are described as overlooking downtown, not clearly mountain views. |
| 113 | pack n play and high chair for a baby | 22095619 | 0 | 0 |   | There is no evidence that the listing provides a pack n play or high chair for a baby. |
| 114 | peaceful retreat but only minutes from town | 18375617 | 2 | 2 |   | Guests repeatedly describe it as peaceful, private, secluded, and only about 10–15 minutes from downtown. |
| 115 | the kids had plenty to do and room to run around | 877551972813715839 | 1 | 1 |   | There is evidence of a pool and gym for kids, and the condo has enough space for families, but nothing clearly shows plenty of room to run around. |
| 116 | great for a couples' getaway | 20663042 | 2 | 2 |   | Guests repeatedly describe it as cozy, private, and perfect for a couples’ or weekend getaway. |
| 117 | beautiful garden to relax in | 5696919 | 2 | 2 |   | Guests repeatedly describe beautiful landscaping, wooded outdoor areas, and a peaceful private setting that is good for relaxing. |
| 118 | pack n play and high chair for a baby | 17826503 | 1 | 1 |   | The listing confirms a pack ’n play/travel crib, but there is no evidence of a high chair. |
| 119 | comfortable bed and great sleep | 14357005 | 2 | 2 |   | Multiple guests explicitly describe the bed as comfortable/soft/comfy and the stay as quiet and peaceful, supporting great sleep. |
| 120 | a place where I can take video calls all day without the connection dropping | 14357005 | 0 | 1 |   | The listing only says it has wifi, with no evidence that the connection is reliable enough for all-day video calls. |
| 121 | sunset views from the deck | 26276337 | 1 | 1 |   | Guests mention mountain and porch views with sunset viewing, but there is no explicit evidence that the deck itself has sunset views. |
| 122 | quiet for remote work | 27566298 | 2 | 2 |   | Guests repeatedly describe the place as very quiet and peaceful, with accommodations that support sleeping and work stays. |
| 123 | porch with rocking chairs to drink coffee in the morning | 29491343 | 1 | 1 |   | The listing has a porch/deck and guests mention morning coffee there, but there’s no evidence of rocking chairs. |
| 124 | private entrance | 24797144 | 2 | 2 |   | The listing explicitly says it has a private entrance, and multiple reviews confirm private entrance/private parking. |
| 125 | farm stay with chickens and fresh eggs | 3649639 | 2 | 1 |   | Guests explicitly mention chickens in the backyard and complimentary fresh eggs, matching the farm stay request. |
| 126 | steep driveway | 11609580 | 2 | 2 |   | Reviews explicitly mention the driveway is steep, confirming the query. |
| 127 | close to the Blue Ridge Parkway | 20801691 | 2 | 2 |   | Reviews repeatedly say the place is close to the Blue Ridge Parkway, including one noting it is right next to it. |
| 128 | nice place to unwind after a long day of hiking | 26829259 | 2 | 2 |   | Guests repeatedly describe it as quiet, relaxing, and a great retreat, with a hot tub for unwinding after a long day. |
| 129 | short drive to the Biltmore Estate | 13206560 | 2 | 2 |   | Reviews explicitly say it’s a short drive to Biltmore and the loft is centrally located in Asheville. |
| 130 | close to the Blue Ridge Parkway | 31834926 | 2 | 2 |   | The listing explicitly says it is 2 miles from the Blue Ridge Parkway, and multiple guests confirm it was close to the parkway. |
| 131 | you can hear the upstairs neighbors walking around | 36241169 | 2 | 2 |   | A review explicitly says it’s a basement unit and you can hear footsteps and voices from upstairs. |
| 132 | short drive to the Biltmore Estate | 20016326 | 2 | 2 |   | Reviews explicitly say it is only a few minutes from the Biltmore Estate and easy to access. |
| 133 | secluded cabin in the woods | 17310280 | 1 | 2 |   | Reviewers describe it as secluded, private, and cabin-like in the mountains/woods, but it is also near downtown Asheville rather than clearly a true cabin in the woods. |
| 134 | near the Grove Park Inn | 15091721 | 0 | 0 |   | The listing is downtown Asheville, but there is no evidence it is near the Grove Park Inn. |
| 135 | fireplace for a winter weekend | 14934441 | 2 | 2 |   | The listing and reviews explicitly mention a fireplace/remote control fireplace and cozy winter-friendly gathering space. |
| 136 | thin walls | 25013010 | 1 | 0 |   | Reviews mention the house is near a busy road and some traffic noise, but there’s no clear evidence of thin interior walls. |
| 137 | board games and a record player | 35737803 | 1 | 1 |   | The listing explicitly has board games, but there is no evidence of a record player. |
| 138 | nice place to unwind after a long day of hiking | 877551972813715839 | 2 | 2 |   | Guests describe it as comfortable, nice, and good for relaxing, with spa amenities and a private living room/patio that support unwinding. |
| 139 | nice place to unwind after a long day of hiking | 20804217 | 2 | 2 |   | Guests repeatedly describe it as peaceful, cozy, and a great place to unwind, especially on the balcony/deck after exploring or hiking. |
| 140 | dog friendly | 47946151 | 2 | 2 |   | The listing explicitly allows pets and multiple reviews confirm dogs staying comfortably, including the fenced yard for dogs. |
| 141 | accessible, no stairs, single level | 45784291 | 0 | 0 |   | The listing is on the second floor and guests report multiple stairs, so it does not match a single-level, no-stairs accessible stay. |
| 142 | nice place to unwind after a long day of hiking | 23523473 | 2 | 2 |   | Guests repeatedly describe it as quiet, cozy, private, and perfect to relax and unwind after hiking. |
| 143 | secluded cabin in the woods | 46562220 | 2 | 2 |   | The listing and reviews explicitly describe the cabin as secluded, wooded, private, and tucked away while still near Asheville. |
| 144 | a place where I can take video calls all day without the connection dropping | 27759123 | 2 | 1 |   | The listing explicitly advertises fast wifi at 551 Mbps and a dedicated workspace, which strongly supports reliable all-day video calls. |
| 145 | didn't feel like we were sharing the place with anyone | 20456656 | 2 | 1 |   | The listing is an entire home/apt with a private suite and separate entry, and reviews describe it as a private, separate apartment next to the hosts' home. |
| 146 | clean and cozy cabin | 38448857 | 2 | 1 |   | Guests repeatedly describe it as very clean and cozy, and the cabin-like tiny house is charming and peaceful. |
| 147 | dedicated desk and monitor for working | 4108784 | 1 | 1 |   | The listing has a dedicated workspace and several guests say it worked well for work trips, but there is no explicit evidence of a dedicated desk plus monitor. |
| 148 | close to the Blue Ridge Parkway | 39577589 | 2 | 2 |   | The listing explicitly says it abuts Blue Ridge Parkway land and is a short hike to the Parkway, and reviews confirm direct access and proximity. |
| 149 | the kids had plenty to do and room to run around | 38849359 | 1 | 1 |   | The listing has a large fenced yard and outdoor space for running around, but there’s no explicit evidence it had plenty for kids to do. |
| 150 | dog friendly | 26038824 | 2 | 2 |   | The listing explicitly says pet-friendly with no pet fees, allows pets, and multiple reviews confirm it is very dog friendly with amenities for dogs. |
| 151 | close to the Blue Ridge Parkway | 20268605 | 2 | 2 |   | Multiple reviews explicitly say it’s close to or near the Blue Ridge Parkway. |
| 152 | short drive to the Biltmore Estate | 38448857 | 2 | 2 |   | The listing is less than one mile from the Biltmore House, and reviews confirm it’s about a 5 minute drive to the Biltmore estate. |
| 153 | host left a thoughtful welcome basket and local recommendations | 8193368 | 2 | 2 |   | Reviews clearly mention thoughtful welcome extras and multiple guests praise the host’s local recommendations. |
| 154 | you can hear the upstairs neighbors walking around | 1332684 | 2 | 2 |   | Several reviews confirm you can hear walking and movement from the upstairs neighbors/house above. |
| 155 | accessible, no stairs, single level | 4448604 | 1 | 1 |   | The listing is single level, but it does not clearly confirm step-free or stair-free accessibility, and one review says it was hard to get to. |
| 156 | didn't feel like we were sharing the place with anyone | 43835750 | 2 | 2 |   | The listing is an entire home/apt and guests describe it as a private, self-contained place that does not feel shared. |
| 157 | dog friendly | 29208295 | 2 | 1 |   | The listing explicitly says it is dog friendly and allows pets, and several reviews confirm guests stayed with dogs. |
| 158 | pack n play and high chair for a baby | 20241154 | 2 | 1 |   | The listing explicitly includes a crib and high chair, and reviews confirm it’s very baby-friendly. |
| 159 | good for a family with toddlers | 908463326021223147 | 1 | 1 |   | The listing is family-friendly and a guest specifically said it was wonderful for a family with a toddler, but another review notes many fragile vases on window sills, which is not ideal for toddlers. |
| 160 | historic Montford neighborhood | 52408697 | 2 | 2 |   | The listing explicitly says it is in the historic Montford neighborhood, and multiple reviews confirm the Montford location. |
| 161 | farm stay with chickens and fresh eggs | 483384 | 1 | 1 |   | Guests confirm chickens on the property, but there’s no evidence of fresh eggs or a true farm stay. |
| 162 | accessible, no stairs, single level | 23451262 | 0 | 0 |   | Reviews mention stairs/spiral staircase, so it is not a no-stairs, single-level stay. |
| 163 | well stocked kitchen for cooking meals | 12543684 | 2 | 2 |   | Reviews repeatedly say the kitchen was well stocked and well equipped for cooking meals. |
| 164 | accessible, no stairs, single level | 22984192 | 0 | 0 |   | Reviews describe multiple stairs, a three-level layout, and a terraced path, so it is not a single-level, no-stairs accessible stay. |
| 165 | great coffee shops nearby | 15718256 | 2 | 2 |   | Multiple reviews explicitly mention coffee shops nearby and the Arts/RAD district location. |
| 166 | tubing on the French Broad River | 35737803 | 0 | 0 |   | No evidence the listing offers tubing or access to the French Broad River. |
| 167 | beautiful garden to relax in | 29098489 | 1 | 1 |   | The reviews describe a beautiful, peaceful wooded setting and relaxing outdoor space, but not an actual garden. |
| 168 | near the Grove Park Inn | 21693285 | 2 | 2 |   | Reviews explicitly say it is convenient to Grove Park and near Beaver Lake, which is in the Grove Park area. |
| 169 | beautiful garden to relax in | 26829259 | 1 | 2 |   | The listing has a backyard, garden view, flowers and many reviews describe it as peaceful and relaxing, but there is no explicit evidence of a beautiful garden specifically for relaxing in. |
| 170 | farm stay with chickens and fresh eggs | 20268605 | 0 | 0 |   | No evidence of chickens, eggs, or a farm stay is provided in the listing or reviews. |
| 171 | blackout curtains | 7665386 | 1 | 0 |   | A guest noted some high windows had no curtains, which weakly suggests blackout curtains are not clearly provided. |
| 172 | free parking | 3040444 | 2 | 2 |   | The listing explicitly offers free parking on premises, and multiple guests confirm parking is provided. |
| 173 | host left a thoughtful welcome basket and local recommendations | 4895765 | 2 | 1 |   | Reviews repeatedly mention thoughtful touches/snacks and lots of local recommendations from the host. |
| 174 | hot tub with mountain views | 4994407 | 2 | 2 |   | Guests repeatedly confirm a hot tub and beautiful mountain views, matching the query directly. |
| 175 | board games and a record player | 47946151 | 0 | 0 |   | The listing mentions a game room and games, but there is no evidence of board games or a record player. |
| 176 | tiny house | 16477857 | 1 | 1 |   | Guests describe it as a small/tiny house, but there’s no clear evidence that it is specifically a tiny house listing or built as one. |
| 177 | board games and a record player | 13206560 | 2 | 2 |   | Guests explicitly mention a turntable/record player with vinyl records, and the listing also includes board games. |
| 178 | accessible, no stairs, single level | 38796139 | 0 | 0 |   | No listing evidence shows the space is accessible, stair-free, or single-level; the review mentioning a climb up the hill suggests the opposite. |
| 179 | thin walls | 32851430 | 0 | 0 |   | No evidence suggests thin walls or excessive noise between rooms; reviews focus on other issues instead. |
| 180 | porch with rocking chairs to drink coffee in the morning | 1586906 | 2 | 1 |   | Guests repeatedly mention sitting on the porch and drinking coffee in the morning, but there is no explicit mention of rocking chairs. |
| 181 | easy self check-in with a keypad | 15091721 | 0 | 1 |   | There is no evidence of a keypad or self check-in system, only that check-in was easy and instructions were clear. |
| 182 | tubing on the French Broad River | 34095689 | 0 | 1 |   | The listing is near the French Broad River, but there is no evidence it offers tubing or river-tubing access. |
| 183 | romantic anniversary trip | 49232318 | 2 | 2 |   | Guests explicitly describe it as perfect for a weekend anniversary trip, with a private hot tub and cozy setting. |
| 184 | secluded cabin in the woods | 39577589 | 1 | 2 |   | The listing is secluded and wooded, but it is a studio attached to a house rather than a standalone cabin in the woods. |
| 185 | tiny house | 17310280 | 2 | 2 |   | The listing is explicitly a tiny house/tiny home, and multiple guests confirm it fits the tiny house need. |
| 186 | dedicated desk and monitor for working | 877551972813715839 | 0 | 0 |   | No evidence of a dedicated desk or monitor for working is provided in the listing or reviews. |
| 187 | quiet for remote work | 51706509 | 2 | 2 |   | Guests repeatedly describe the place as quiet and peaceful, and it has a dedicated workspace for remote work. |
| 188 | great coffee shops nearby | 30853857 | 2 | 2 |   | Multiple reviews explicitly say it is within walking distance of coffee shops and cafés. |
| 189 | is the road up to the house okay for a regular car in winter | 38935174 | 1 | 0 |   | Reviews mention steep roads and a hill, but there’s no clear evidence about winter drivability or whether a regular car can manage it. |
| 190 | close to the Asheville airport | 38817764 | 0 | 0 |   | The listing mentions being near downtown Asheville, but there is no evidence it is close to the Asheville airport. |
| 191 | somewhere I won't hear traffic at night | 23343151 | 2 | 2 |   | Guests repeatedly describe the condo as quiet and surprisingly free of road/interstate noise, even though it is downtown. |
| 192 | good for a family with toddlers | 40784083 | 2 | 2 |   | Reviews and amenities explicitly show it’s family-friendly for toddlers, with a crib, outdoor playground, fenced yard, and multiple guests praising it for families with little kids. |
| 193 | sunset views from the deck | 44299517 | 2 | 2 |   | The listing and reviews clearly confirm beautiful sunset views from the deck. |
| 194 | porch with rocking chairs to drink coffee in the morning | 12848084 | 2 | 1 |   | Reviews explicitly mention chairs on the porch and enjoying morning coffee with the mountain view. |
| 195 | private entrance | 2411109 | 1 | 0 |   | Reviews mention an easy entrance, but there is no clear evidence of a separate private entrance. |
| 196 | beautiful garden to relax in | 32851430 | 1 | 1 |   | The listing has a backyard and nature/relaxing reviews, but there is no explicit evidence of a beautiful garden. |
| 197 | good for a family with toddlers | 20241154 | 2 | 2 |   | Reviews and amenities explicitly say it is family-friendly and toddler-ready, with cribs, baby gates, toys, and changing areas. |
| 198 | clean and cozy cabin | 43256573 | 2 | 2 |   | Reviews repeatedly describe the cabin as clean and cozy, directly matching the query. |
| 199 | well stocked kitchen for cooking meals | 16477857 | 2 | 2 |   | Multiple reviews explicitly say the kitchen was well equipped/well stocked and that they cooked meals there. |
| 200 | dog friendly | 19326768 | 2 | 2 |   | The listing explicitly says dogs stay free and pet-friendly, and multiple reviews confirm guests stayed with dogs happily. |
| 201 | near the Grove Park Inn | 15510852 | 0 | 0 |   | The listing is downtown Asheville, but there is no evidence it is near the Grove Park Inn. |
| 202 | fireplace for a winter weekend | 20473937 | 1 | 1 |   | The listing has fireplaces mentioned in reviews, but there’s no clear evidence they are usable or especially suited to a winter weekend. |
