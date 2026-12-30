# Hard-query relevance judgments: hand-check sheet

A seeded 20% sample of `qrels_hard.json`, graded by the primary judge (gpt-5.4-mini) and independently by a
second judge (gpt-5.5). Fill the **Human** column with 0/1/2.

| # | Query | Listing | Primary | Second | Human | Primary's reason |
|---|---|---|---|---|---|---|
| 1 | Pisgah National Forest | 23874576 | 1 | 2 |   | The reviews mention easy access to Pisgah National Forest, but the listing is mainly for a West Asheville stay and does not clearly place it at or near the forest. |
| 2 | Mission Hospital | 10360188 | 0 | 0 |   | The listing is near downtown Asheville, but there is no evidence it is specifically near Mission Hospital. |
| 3 | Black Mountain | 39577589 | 1 | 1 |   | Guests mention it is minutes from Black Mountain, but the listing is in Asheville and does not show it is actually in Black Mountain. |
| 4 | breakfast goodies waiting for us when we arrived | 3649639 | 2 | 2 |   | Reviews mention little treats left in the fridge and thoughtful touches, plus coffee/essentials are listed, supporting breakfast goodies on arrival. |
| 5 | safe to arrive late at night with no fuss | 7418991 | 1 | 2 |   | The listing offers self check-in and easy check-in, but reviews mention street noise and weekend noise, so late-night arrival is only partially supported. |
| 6 | brunch spots like Biscuit Head nearby | 33665924 | 1 | 1 |   | There’s evidence of being close enough to Asheville for a Biscuit Head breakfast delivery, but no explicit proof of nearby brunch spots in general. |
| 7 | breakfast goodies waiting for us when we arrived | 1066156 | 2 | 2 |   | Multiple reviews mention fresh eggs, honey, and coffee cream provided on arrival, which matches the breakfast goodies need. |
| 8 | Pisgah National Forest | 660702 | 0 | 1 |   | The listing is in Asheville and mentions a backpacking trip in Pisgah, but it does not explicitly show access to or proximity to Pisgah National Forest. |
| 9 | safe to arrive late at night with no fuss | 47330330 | 2 | 2 |   | A guest explicitly said they felt safe and comfortable arriving late at night, and the listing also notes self check-in in a quiet neighborhood. |
| 10 | room for the kids to run around outside | 22308959 | 1 | 2 |   | There is a spacious backyard/yard and several reviews mention kids enjoying the outdoor areas, but there is no explicit evidence of a safe open space specifically for kids to run around outside. |
| 11 | photos didn't match what we found when we got there | 21631995 | 1 | 0 |   | One guest said the place matched the photos, but another reported a smell issue and did not stay, so there is mixed evidence about the listing matching expectations. |
| 12 | room for the kids to run around outside | 20241154 | 1 | 1 |   | The listing has a large wooded acre and outdoor deck, but there is no explicit evidence of a safe open outdoor area for kids to run around. |
| 13 | near the Botanical Gardens and the university | 33362049 | 0 | 0 |   | The listing is in the River Arts District near downtown and the river, but there is no evidence it is near the Botanical Gardens or the university. |
| 14 | romantic getaway for our anniversary | 16977918 | 2 | 2 |   | The cabin is described and reviewed as quiet, cozy, and romantic-feeling, making it a strong fit for an anniversary getaway. |
| 15 | cozy spot to curl up by the fire on a cold night | 20456656 | 0 | 1 |   | No fireplace or fire feature is mentioned, so there’s no evidence it’s a place to curl up by the fire. |
| 16 | breakfast goodies waiting for us when we arrived | 47767006 | 1 | 1 |   | Reviews mention snacks, beverages, and other welcome treats, but there is no explicit evidence of breakfast goodies specifically. |
| 17 | somewhere my elderly parents won't have to climb stairs | 33362049 | 1 | 0 |   | The listing is a second-floor apartment, so stairs are likely required, and there’s no evidence of step-free access or an elevator. |
| 18 | stroll to Biltmore Village without needing the car | 24797144 | 1 | 0 |   | Reviews say it’s convenient to Biltmore Village, but the listing only explicitly confirms a 12-minute drive to Biltmore, not walking access without a car. |
| 19 | base for scenic drives to see the fall colors | 4994407 | 1 | 1 |   | It’s a scenic Asheville base close to downtown and hikes, but there’s no explicit evidence it’s especially suited for fall foliage scenic drives. |
| 20 | dog friendly near the French Broad River | 29208295 | 2 | 1 |   | The listing is explicitly dog friendly and guests confirm pets are welcome, with several reviews noting stays with dogs. |
| 21 | dog friendly near the French Broad River | 39811858 | 2 | 2 |   | The listing allows pets and multiple reviews confirm it is dog friendly, with one noting it is close to a park along the French Broad River. |
| 22 | cozy spot to curl up by the fire on a cold night | 38796139 | 1 | 0 |   | The reviews describe the room as cozy and comfortable on chilly nights, but there is no evidence of a fireplace or actual fire to curl up by. |
| 23 | base for scenic drives to see the fall colors | 38597290 | 2 | 2 |   | Guests specifically mention beautiful drives on the parkway and fall foliage, making it a strong base for scenic fall-color drives. |
| 24 | somewhere my elderly parents won't have to climb stairs | 40784083 | 2 | 2 |   | A guest specifically said two elderly mothers stayed downstairs and didn’t have to worry about the stairs. |
| 25 | Black Mountain | 4994407 | 0 | 0 |   | The listing is in Asheville and mentions mountain views, but there is no evidence it is in or specifically relevant to Black Mountain. |
| 26 | close to Grove Park Inn but peaceful at night | 908463326021223147 | 1 | 1 |   | Reviews show it is peaceful at night, but there is no evidence it is close to Grove Park Inn. |
| 27 | walking distance to a show at the Orange Peel | 45438852 | 0 | 0 |   | The listing is in West Asheville and reviews mention walks to local spots, but there is no evidence it is within walking distance of the Orange Peel. |
| 28 | a place to recharge far from city noise | 35737803 | 2 | 2 |   | Guests repeatedly describe it as secluded, peaceful, and a mountain retreat away from noise, with nature views and a cozy atmosphere. |
| 29 | quick drive to Bent Creek for mountain biking | 17649947 | 1 | 1 |   | The listing is in Asheville and reviews show easy access to downtown and nearby parks, but there is no explicit evidence that Bent Creek for mountain biking is a quick drive away. |
| 30 | walk to Haywood Road for dinner and drinks | 6054250 | 2 | 2 |   | Reviews confirm it’s a few blocks from Haywood Road and very walkable to restaurants and drinks. |
| 31 | Orange Peel | 31902908 | 0 | 1 |   | The listing is in Asheville and there is no evidence it is related to Orange Peel the venue or area. |
| 32 | feels secluded but still a short drive to town | 15568000 | 2 | 2 |   | The listing and reviews clearly say it feels secluded/remote while still being about 15-20 minutes from downtown Asheville. |
| 33 | Orange Peel | 20855873 | 2 | 2 |   | Guests explicitly say it is right near the Orange Peel and walkable to it. |
| 34 | historic neighborhood like Montford with character | 3649639 | 2 | 2 |   | Reviews explicitly place the listing in historic Montford and describe it as a charming historic neighborhood like the one requested. |
| 35 | host goes above and beyond with thoughtful touches | 24894370 | 2 | 2 |   | Multiple reviews explicitly say the host goes above and beyond and adds thoughtful extra touches. |
| 36 | dog friendly near the French Broad River | 14751215 | 1 | 1 |   | The listing is clearly dog friendly, but there is no evidence it is near the French Broad River. |
| 37 | reliable connection for video calls all week | 20504787 | 1 | 1 |   | WiFi is listed and most stays went well, but one review reports no WiFi and trouble working, so reliability for all-week video calls is not clearly supported. |
| 38 | safe to arrive late at night with no fuss | 12286328 | 1 | 1 |   | The listing shows self check-in, keypad access, and guests report smooth/easy check-in, but there’s no explicit evidence about late-night arrival being hassle-free. |
| 39 | walk to Haywood Road for dinner and drinks | 47330330 | 2 | 2 |   | The listing explicitly says it is walkable to Haywood Road, and reviews confirm an easy walk to Haywood and nearby restaurants/breweries. |
| 40 | near the Botanical Gardens and the university | 16477857 | 1 | 1 |   | The listing is near downtown and the greenway to the Botanical Gardens, but there is no explicit evidence it is near the university. |
| 41 | walking distance to a show at the Orange Peel | 16003488 | 2 | 2 |   | Reviews explicitly say it’s an easy walk to the Orange Peel and downtown Asheville. |
| 42 | kitchen good enough to cook big family dinners | 27853519 | 0 | 0 |   | The listing is a private room with a microwave and mini fridge, not evidence of a kitchen suitable for cooking big family dinners. |
| 43 | kitchen good enough to cook big family dinners | 17826503 | 1 | 0 |   | Guests say the kitchen/kitchenette is useful and has cooking basics, but one review notes there is no oven and it may not be good for heavy cooking, so big family dinners aren’t clearly supported. |
| 44 | Mission Hospital | 26829259 | 0 | 1 |   | No evidence the listing is near Mission Hospital or serves that specific need. |
| 45 | Mission Hospital | 11947108 | 2 | 2 |   | Reviews explicitly say it is a great location to Mission Hospital and perfect for walking to the hospital. |
| 46 | a place to recharge far from city noise | 39487580 | 2 | 2 |   | Reviews repeatedly describe it as peaceful, quiet, private, and a retreat away from downtown/city bustle. |
| 47 | we could not sleep because of the neighbors | 39811858 | 2 | 2 |   | Guests repeatedly report upstairs/family noise and mention difficulty sleeping due to it, which directly matches the query. |
| 48 | kitchen good enough to cook big family dinners | 34095689 | 1 | 1 |   | It has a kitchen with stove, oven, dishwasher, and dining table, but reviews only weakly support cooking and mention the stove had an issue. |
| 49 | Mission Hospital | 40274759 | 0 | 1 |   | No evidence suggests the listing is near or related to Mission Hospital. |
| 50 | Haywood Road | 38538781 | 2 | 2 |   | The listing and multiple reviews explicitly say it is on/near Haywood Road and walkable to restaurants and shops there. |
| 51 | quick drive to Bent Creek for mountain biking | 18521819 | 1 | 1 |   | The listing mentions quick access to the Blue Ridge Parkway and mountain activities, but it does not explicitly say Bent Creek or mountain biking. |
| 52 | Grove Park Inn | 38540766 | 0 | 1 |   | The listing is for a downtown Asheville bungalow and only mentions reading about Grove Park Inn, with no evidence it is the Grove Park Inn or directly related to it. |
| 53 | UNC Asheville | 24916446 | 2 | 2 |   | A guest explicitly said it was a great place to stay while visiting UNC Asheville. |
| 54 | cozy spot to curl up by the fire on a cold night | 36727850 | 2 | 2 |   | The listing explicitly has a gas fireplace, and multiple guests say they enjoyed the fireplace and cozy atmosphere. |
| 55 | base for scenic drives to see the fall colors | 15718256 | 1 | 1 |   | The listing is a good base for exploring Asheville by car, but there is no explicit evidence that it’s a base for scenic fall-color drives specifically. |
| 56 | Folk Art Center | 31186872 | 0 | 0 |   | There is no evidence this listing is near or related to the Folk Art Center. |
| 57 | host goes above and beyond with thoughtful touches | 31460257 | 2 | 2 |   | Reviews repeatedly mention thoughtful touches like cookies, stocked drinks, helpful notes, gifts, and extra care from the host. |
| 58 | near the Botanical Gardens and the university | 18784621 | 0 | 0 |   | The listing is downtown and near restaurants, but there is no evidence it is near the Botanical Gardens or the university. |
| 59 | Wicked Weed | 14751215 | 0 | 1 |   | No evidence links this listing to Wicked Weed specifically, only to Asheville-area amenities and attractions. |
| 60 | room for the kids to run around outside | 14751215 | 2 | 2 |   | Guests repeatedly confirm a large fenced backyard where kids and dogs can run around, so it clearly fits the need for outdoor play space. |
| 61 | brunch spots like Biscuit Head nearby | 26276337 | 1 | 1 |   | The listing is near downtown Asheville and guests mention nearby breakfast spots, but there’s no evidence of Biscuit Head or similar brunch spots specifically. |
| 62 | quick drive to Bent Creek for mountain biking | 21013638 | 1 | 0 |   | The listing is near the Blue Ridge Parkway and downtown Asheville, but there is no explicit evidence it is a quick drive to Bent Creek specifically for mountain biking. |
| 63 | Sunny Point Cafe | 43835750 | 1 | 1 |   | The listing is in West Asheville near cafes and restaurants, but there is no explicit evidence that it is Sunny Point Cafe specifically or directly adjacent to it. |
| 64 | Black Mountain | 17310280 | 1 | 0 |   | The listing is in Asheville’s mountains with views and easy access to nearby areas, but there is no explicit evidence it is in or specifically suited to Black Mountain. |
| 65 | romantic getaway for our anniversary | 47767006 | 2 | 2 |   | Reviews repeatedly describe it as a romantic, anniversary, couples getaway with hot tub and thoughtful touches. |
| 66 | Wicked Weed | 12848084 | 0 | 1 |   | No listing facts or reviews mention Wicked Weed or a nearby connection to it. |
| 67 | near the Arboretum for long hikes | 24894370 | 1 | 0 |   | It’s near downtown Asheville with hiking-related reviews, but there’s no explicit evidence it’s near the Arboretum or ideal for long hikes. |
| 68 | Weaverville | 17649947 | 0 | 0 |   | The listing is in Asheville/West Asheville, with no evidence it is in or specifically near Weaverville. |
| 69 | cozy spot to curl up by the fire on a cold night | 46584746 | 2 | 2 |   | Guests describe it as cozy and specifically praise the hot tub and fire pit for cold nights. |
| 70 | a place to recharge far from city noise | 32424479 | 2 | 2 |   | Guests repeatedly describe it as quiet, peaceful, and relaxing, with the listing emphasizing a peaceful retreat and private bungalow. |
| 71 | somewhere my elderly parents won't have to climb stairs | 31186872 | 1 | 0 |   | There are stairs at the entrance and no handrails, so it may not suit elderly parents who should avoid climbing stairs. |
| 72 | near the Botanical Gardens and the university | 3040444 | 1 | 1 |   | Reviews mention walking to downtown and the Botanical Garden, but there is no evidence it is near the university. |
| 73 | we could not sleep because of the neighbors | 12944995 | 2 | 1 |   | Reviews explicitly mention loud upstairs guests and noise affecting sleep, matching the concern about neighbors. |
| 74 | reliable connection for video calls all week | 4448604 | 1 | 1 |   | Reviews mention a nice Wi‑Fi connection, but there is no explicit evidence it is reliable for video calls all week. |
| 75 | base for scenic drives to see the fall colors | 23874576 | 1 | 1 |   | The listing is a good base for Asheville area exploring and trailheads, but there is no explicit evidence it is suited for scenic drives to see fall colors. |
| 76 | base for scenic drives to see the fall colors | 33522770 | 1 | 1 |   | It’s a good Asheville base with nearby mountains and hiking, but there’s no explicit evidence it’s specifically for scenic drives to fall colors. |
| 77 | cozy spot to curl up by the fire on a cold night | 20663042 | 0 | 1 |   | The listing is cozy, but there is no evidence of a fire or fireplace for curling up by. |
| 78 | French Broad River | 20208429 | 1 | 1 |   | Guests confirm easy access to the River Arts District, but there is no explicit evidence of the French Broad River itself. |
| 79 | Grove Park Inn | 31460257 | 2 | 2 |   | Reviews repeatedly say the listing is very close to, a short drive to, or even walkable to Grove Park Inn. |
| 80 | quick drive to Bent Creek for mountain biking | 22517744 | 2 | 2 |   | The listing is a quick drive to Bent Creek and reviews specifically confirm easy access to Bent Creek Forest/Experimental Forest and nearby mountain biking trails. |
| 81 | historic neighborhood like Montford with character | 31407515 | 2 | 2 |   | The listing is explicitly in Montford, described as a cherished historic neighborhood, and reviews confirm its historic district character. |
| 82 | Sierra Nevada brewery | 47405082 | 2 | 2 |   | The listing explicitly says Sierra Nevada is 5.7 miles away, and multiple reviews confirm easy access to Sierra Nevada. |
| 83 | historic neighborhood like Montford with character | 20208429 | 1 | 2 |   | The listing is historic and full of character, but it’s in downtown/River Arts District rather than clearly in a neighborhood like Montford. |
| 84 | brunch spots like Biscuit Head nearby | 13582513 | 1 | 1 |   | The listing is near restaurants and coffee shops, but there is no explicit evidence of brunch spots like Biscuit Head specifically nearby. |
| 85 | breakfast goodies waiting for us when we arrived | 23558686 | 2 | 1 |   | Reviews mention bottled water and treats waiting on the table, plus snacks and coffee/tea, which fits the request for breakfast goodies on arrival. |
| 86 | Orange Peel | 46579429 | 2 | 2 |   | A review says an Uber to the Orange Peel was only about 5 minutes and very cheap, indicating the listing is well-suited for that destination. |
| 87 | breakfast goodies waiting for us when we arrived | 21693285 | 1 | 1 |   | The listing includes breakfast as an amenity, but there is no explicit evidence of breakfast goodies waiting on arrival. |
| 88 | near the Arboretum for long hikes | 27156940 | 0 | 1 |   | The listing is near downtown Asheville, but there is no evidence it is near the Arboretum or specifically suited to long hikes there. |
| 89 | UNC Asheville | 20208429 | 0 | 0 |   | The listing is in downtown Asheville, but there is no evidence it is specifically near or suitable for UNC Asheville. |
| 90 | historic neighborhood like Montford with character | 50156368 | 2 | 2 |   | The listing is explicitly in historic Montford and reviews repeatedly describe it as a charming, walkable historic neighborhood with character. |
| 91 | photos didn't match what we found when we got there | 38817764 | 0 | 1 |   | The reviews mention maintenance, cleanliness, and address issues, but none indicate that the photos did not match the actual property. |
| 92 | photos didn't match what we found when we got there | 4108784 | 2 | 2 |   | A review explicitly says the listing did not match its photos and that the outside was not truly represented. |
| 93 | cozy spot to curl up by the fire on a cold night | 19561946 | 0 | 1 |   | The listing is cozy, but there’s no evidence of a fireplace or fire for curling up by on a cold night. |
| 94 | Weaverville | 24280176 | 0 | 0 |   | The listing is near Asheville/Biltmore, but there is no evidence it is in or specifically relevant to Weaverville. |
| 95 | comfortable stay for family visiting Mission Hospital | 40087092 | 1 | 1 |   | The listing is clean, comfortable, and convenient, but there is no explicit evidence that it suits a family or is near Mission Hospital. |
| 96 | safe to arrive late at night with no fuss | 23558686 | 2 | 2 |   | The listing explicitly offers self check-in and late-night check-ins, and reviews confirm easy, clear late arrivals. |
| 97 | safe to arrive late at night with no fuss | 40274759 | 1 | 1 |   | Reviews suggest safe, easy check-in and quiet, but there is no explicit evidence about late-night arrival with no fuss. |
| 98 | photos didn't match what we found when we got there | 25519626 | 0 | 0 |   | Reviews say the place matched or exceeded the photos, so there is no evidence of a photo mismatch. |
| 99 | Orange Peel | 15510852 | 2 | 2 |   | Guests explicitly say it is a great location for concerts at the Orange Peel and walkable to it. |
| 100 | safe to arrive late at night with no fuss | 30853857 | 2 | 2 |   | Reviews mention a safe neighborhood, self check-in, and easy late-night walking/parking with no issues. |
| 101 | we could not sleep because of the neighbors | 40784083 | 0 | 0 |   | Reviews describe the home as quiet and peaceful, with no evidence of disruptive neighbors or sleep problems. |
| 102 | Grove Park Inn | 1586906 | 0 | 0 |   | No evidence links this listing to Grove Park Inn specifically. |
| 103 | Weaverville | 17634705 | 0 | 0 |   | The listing is in West Asheville, with no evidence that it is in or near Weaverville. |
| 104 | a place to recharge far from city noise | 18375617 | 2 | 2 |   | Guests repeatedly describe it as quiet, private, peaceful, secluded, and a good place to relax or recharge away from city noise. |
| 105 | Wicked Weed | 18017043 | 2 | 2 |   | Guests specifically mention it is within walking distance to Wicked Weed and other downtown breweries. |
| 106 | reliable connection for video calls all week | 31493518 | 1 | 1 |   | The listing has WiFi, but there is no explicit evidence that the connection is reliable enough for video calls all week. |
| 107 | close to Grove Park Inn but peaceful at night | 34095689 | 2 | 2 |   | A review says it was a short Uber drive to Grove Park Inn and the neighborhood was quiet, which matches both parts of the query. |
| 108 | cozy spot to curl up by the fire on a cold night | 35737803 | 2 | 2 |   | The listing explicitly has a wood-burning indoor fireplace and guests repeatedly describe it as cozy, making it a good fit for curling up by the fire on a cold night. |
| 109 | walk to Haywood Road for dinner and drinks | 16003488 | 1 | 0 |   | Guests confirm it is very walkable to downtown restaurants and bars, but there is no explicit evidence about Haywood Road specifically. |
| 110 | dog friendly near the French Broad River | 21947972 | 1 | 1 |   | The listing is clearly dog friendly, but there is no explicit evidence that it is near the French Broad River. |
| 111 | trip to the casino at Harrah's | 25013010 | 2 | 0 |   | A guest explicitly says it’s an easy walk to Harrah’s for shows, so the listing clearly fits a casino trip there. |
| 112 | Sierra Nevada brewery | 14168464 | 0 | 0 |   | The listing is near downtown breweries, but there is no evidence it is specifically near Sierra Nevada brewery. |
| 113 | Sierra Nevada brewery | 33362049 | 1 | 0 |   | The listing is clearly near New Belgium Brewery, but there is no evidence it is near Sierra Nevada Brewery. |
| 114 | Orange Peel | 43615196 | 2 | 2 |   | The listing explicitly says it is a 3-minute walk to The Orange Peel, and multiple guests confirm it is very close and ideal for concerts there. |
| 115 | Grove Park Inn | 21693285 | 1 | 2 |   | The listing is near Grove Park and downtown Asheville, but there is no explicit evidence it is Grove Park Inn specifically. |
| 116 | host goes above and beyond with thoughtful touches | 23523473 | 2 | 2 |   | Multiple reviews say the hosts were thoughtful, went above and beyond, and included many extra touches and proactive communication. |
| 117 | feels secluded but still a short drive to town | 38849359 | 2 | 2 |   | Reviews and description say it feels private/secluded and is only a short drive to downtown Asheville. |
| 118 | feels secluded but still a short drive to town | 15530268 | 2 | 2 |   | Guests repeatedly describe it as quiet, secluded, and still a short/easy drive to downtown. |
| 119 | base for scenic drives to see the fall colors | 27461996 | 2 | 2 |   | Guests explicitly say it was a great jumping off point for seeing fall colors in the mountains, and it’s close to Asheville and nearby hiking/driving areas. |
| 120 | close to Grove Park Inn but peaceful at night | 11609580 | 2 | 2 |   | It is explicitly a short walk from Grove Park Inn and multiple guests describe the neighborhood and stay as quiet and peaceful at night. |
| 121 | comfortable stay for family visiting Mission Hospital | 39170705 | 1 | 1 |   | The listing is comfortable and family-friendly, but there is no evidence it is near Mission Hospital specifically. |
| 122 | near the Arboretum for long hikes | 31834926 | 1 | 2 |   | The listing is about 15 minutes from the Arboretum and near hiking trails, but there is no explicit evidence that it is near the Arboretum specifically for long hikes. |
| 123 | Folk Art Center | 5481195 | 0 | 0 |   | No evidence in the listing or reviews that it is near Folk Art Center. |
| 124 | comfortable stay for family visiting Mission Hospital | 29026930 | 2 | 2 |   | Guests explicitly say the place was convenient to Mission Hospital and comfortable for a family stay. |
| 125 | Mission Hospital | 29026930 | 2 | 2 |   | A guest explicitly said it was very convenient to Mission Hospital, so the listing clearly matches the query. |
| 126 | base for scenic drives to see the fall colors | 32415241 | 2 | 2 |   | It’s explicitly near the Blue Ridge Parkway and mountain scenic drives, making it a strong base for fall-color drives. |
| 127 | close to Grove Park Inn but peaceful at night | 17591050 | 2 | 2 |   | The listing is very close to the Grove Park Inn, and multiple reviews describe the neighborhood as quiet, peaceful, and good for sleeping at night. |
| 128 | walking distance to a show at the Orange Peel | 46277556 | 2 | 2 |   | Reviews explicitly say it is within walking distance of the Orange Peel, including less than a mile away. |
| 129 | Sunny Point Cafe | 20801691 | 1 | 1 |   | Guests mention Sunny Point Cafe as a breakfast recommendation, but the listing does not show it is specifically near or related to that cafe. |
| 130 | reliable connection for video calls all week | 41800927 | 1 | 1 |   | Fast wifi is listed and some guests managed to work, but reviews also mention internet outages and only mediocre speed, so reliability for all-week video calls is uncertain. |
| 131 | Mission Hospital | 23076921 | 1 | 2 |   | A reviewer mentions staying there while working at Mission Hospital, but there is no explicit evidence that the listing is near or suited to Mission Hospital. |
| 132 | breakfast goodies waiting for us when we arrived | 26276337 | 1 | 0 |   | Reviews mention breakfast on the porch, but there is no evidence of breakfast goodies waiting for guests on arrival. |
| 133 | comfortable stay for family visiting Mission Hospital | 15647883 | 0 | 1 |   | The listing is a studio for 2 in West Asheville with no evidence of being suitable for a family or near Mission Hospital. |
| 134 | we could not sleep because of the neighbors | 38935174 | 0 | 0 |   | Reviews describe the neighborhood as quiet and calm, with no evidence of disruptive neighbors keeping guests awake. |
| 135 | kitchen good enough to cook big family dinners | 44299517 | 2 | 2 |   | Reviews repeatedly say the kitchen was great, fully equipped, and used for large family dinners and holiday meals. |
| 136 | close to Grove Park Inn but peaceful at night | 21693285 | 1 | 1 |   | It is near Grove Park Inn and many reviews describe it as quiet or peaceful, but one review notes it may be noisy for light sleepers because it sits below the main house. |
| 137 | romantic getaway for our anniversary | 39440197 | 2 | 2 |   | Guests repeatedly describe it as romantic, private, peaceful, and ideal for anniversaries or couples getaways with hot tub/sauna amenities. |
| 138 | Wicked Weed | 15091721 | 1 | 1 |   | The listing is clearly downtown and walkable to restaurants, and one review mentions Wicked Weed Brewing, but there is no explicit evidence it is near or suited specifically for Wicked Weed. |
| 139 | cozy spot to curl up by the fire on a cold night | 17634705 | 2 | 1 |   | Guests repeatedly describe it as cozy and perfect for a cozy night, with strong comfort and heating, though no fireplace is explicitly mentioned. |
| 140 | somewhere my elderly parents won't have to climb stairs | 20241154 | 1 | 0 |   | The listing mentions stairs and stair gates, but there is no evidence it is stair-free or suitable for parents who cannot climb stairs. |
