#!/bin/bash

RED='\033[0;31m'
BLUE='\033[0;34m'
GREEN='\033[0;32m'
NC='\033[0m' # No Color

docker_opensearch_image="ac2-local-opensearch"

echo "stop $docker_opensearch_image..."
docker rm -f $docker_opensearch_image 2>/dev/null
docker rm -f eoi-local-elasticsearch 2>/dev/null

echo "start opensearch image..."

docker run -d --name $docker_opensearch_image  -it -p 9200:9200 -p 9600:9600 -e "discovery.type=single-node" -e "plugins.security.disabled=true" opensearchproject/opensearch:1.3.20

sleep 5
printf "\n${BLUE}create schema..${NC}\n"

while [ "$a" != "1" ]
do
    sleep 2
    printf "."
    a=$(curl http://localhost:9200 2>/dev/null |grep minimum_wire_compatibility_version -c)
done
create_index(){
    url=$1
    env=$2
    x="${url}/httpscope_${env}"
    curl  --location --request DELETE $x >/dev/null 2> /dev/null
    printf "\n${GREEN}create index ${x}${NC}\n"
    curl  --location --request PUT $x \
    --header 'Content-Type: application/json' \
    --data-raw '{
                   "mappings":{
                      "properties":{
                         "children":{
                            "type":"nested",
                            "properties":{
                               "direction":{
                                  "type":"keyword",
                                  "index":false
                               },
                               "user":{
                                  "type":"keyword",
                                  "index":false
                               },
                               "domain":{
                                  "type":"keyword"
                               },
                               "api":{
                                  "type":"keyword",
                                  "index":false
                               },
                               "endpoint":{
                                  "type":"keyword",
                                  "index":false
                               },
                               "error":{
                                  "type":"boolean"
                               },
                               "id":{
                                  "type":"keyword"
                               },
                               "info":{
                                  "type":"keyword",
                                  "index":false
                               },
                              "line": {
                                       "type": "object",
                                       "properties": {
                                         "class": { "type": "keyword", "index": false },
                                         "file": { "type": "keyword", "index": false },
                                         "line": { "type": "integer", "index": false },
                                         "method": { "type": "keyword", "index": false }
                                       }
                                },
                               "session":{
                                  "type":"keyword",
                                  "index":false
                               },
                               "method":{
                                  "type":"keyword",
                                  "index":false
                               },
                               "modify_date":{
                                  "type":"date",
                                  "format":"yyyy-MM-dd HH:mm:ss"
                               },
                               "status":{
                                  "type":"integer",
                                  "index":false
                               }
                            }
                         },
                         "direction":{
                            "type":"keyword",
                            "index":false
                         },
                         "api":{
                            "type":"keyword",
                            "index":false
                         },
                         "domain":{
                            "type":"keyword",
                            "index":false
                         },
                         "domains":{
                            "type":"keyword"
                         },
                         "session":{
                            "type":"keyword",
                            "index":false
                         },
                         "endpoint":{
                            "type":"keyword",
                            "index":false
                         },
                         "error":{
                            "type":"boolean"
                         },
                         "id":{
                            "type":"keyword"
                         },
                         "ids":{
                            "type":"keyword"
                         },
                         "method":{
                            "type":"keyword",
                            "index":false
                         },
                        "line": {
                              "type": "object",
                              "properties": {
                                "class": { "type": "keyword", "index": false },
                                "file": { "type": "keyword", "index": false },
                                "line": { "type": "integer", "index": false },
                                "method": { "type": "keyword", "index": false }
                              }
                            },
                         "modify_date":{
                            "type":"date",
                            "format":"yyyy-MM-dd HH:mm:ss"
                         },
                         "status":{
                            "type":"integer",
                            "index":false
                         }
                      }
                   }
                }'
    x="${url}/httpscope_response_payload_${env}"
    printf "\n${GREEN}create index ${x}${NC}\n"
    curl  --location --request DELETE $x >/dev/null 2> /dev/null
    curl  --location --request PUT $x \
    --header 'Content-Type: application/json' \
    --data '{
      "mappings": {
        "properties": {
         "modify_date":{
             "type":"date",
             "format": "yyyy-MM-dd HH:mm:ss"
          },
          "payload": {
            "type": "text", "index":false
          }
        }
      }
    }'
    x="${url}/httpscope_request_payload_${env}"
    printf "\n${GREEN}create index ${x}${NC}\n"
    curl  --location --request DELETE $x >/dev/null 2> /dev/null
    curl  --location --request PUT $x \
    --header 'Content-Type: application/json' \
    --data '{
      "mappings": {
        "properties": {
          "modify_date":{
              "type":"date",
               "format": "yyyy-MM-dd HH:mm:ss"
          },
          "payload": {
            "type": "text", "index":false
          }
        }
      }
    }'
} # end create_index()
create_index "http://localhost:9200" local
create_index "http://localhost:9200" it

echo
curl --location --request PUT 'http://localhost:9200/_cluster/settings' \
--header 'Content-Type: application/json' \
--data-raw '{
  "transient": {
    "cluster.routing.allocation.disk.watermark.low": "5gb",
    "cluster.routing.allocation.disk.watermark.high": "3gb",
    "cluster.routing.allocation.disk.watermark.flood_stage": "1gb",
    "cluster.info.update.interval": "1m"
  }
}'

a=$(curl -s -o /dev/null -w "%{http_code}"  http://localhost:9200/httpscope_it/_search)

if [[ $a != "200" ]]
then
  printf "${RED}error starting opensearch${NC}\n"
  exit 1
else
  printf "\n${BLUE}started${NC}\n"
fi

exit 0


